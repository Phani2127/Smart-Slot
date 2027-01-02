package com.smartslot.receipt.service;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.AppointmentServiceItem;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.appointment.repository.AppointmentServiceItemRepository;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.common.util.TokenHashUtil;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.receipt.dto.AdditionalChargeInput;
import com.smartslot.receipt.dto.IssueReceiptRequest;
import com.smartslot.receipt.dto.OwnerReceiptsPageResponse;
import com.smartslot.receipt.dto.ReceiptItemResponse;
import com.smartslot.receipt.dto.ReceiptPaymentResponse;
import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.receipt.dto.RecordPaymentRequest;
import com.smartslot.receipt.entity.DiscountType;
import com.smartslot.receipt.entity.PaymentMethod;
import com.smartslot.receipt.entity.PaymentStatus;
import com.smartslot.receipt.entity.Receipt;
import com.smartslot.receipt.entity.ReceiptItem;
import com.smartslot.receipt.entity.ReceiptItemType;
import com.smartslot.receipt.entity.ReceiptPayment;
import com.smartslot.receipt.repository.ReceiptItemRepository;
import com.smartslot.receipt.repository.ReceiptPaymentRepository;
import com.smartslot.receipt.repository.ReceiptRepository;
import com.smartslot.security.OwnershipValidator;
import com.smartslot.security.UserPrincipal;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class ReceiptService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptService.class);
    private static final String REF_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter RCP_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ReceiptRepository receiptRepository;
    private final ReceiptItemRepository itemRepository;
    private final ReceiptPaymentRepository paymentRepository;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentServiceItemRepository appointmentServiceItemRepository;
    private final ShopService shopService;
    private final OwnershipValidator ownershipValidator;
    private final NotificationService notificationService;
    private final ReceiptPdfGenerator pdfGenerator;
    private final JavaMailSender mailSender;
    private final Clock clock;
    private final String fromEmail;
    private final String defaultCurrency;

    public ReceiptService(ReceiptRepository receiptRepository,
                          ReceiptItemRepository itemRepository,
                          ReceiptPaymentRepository paymentRepository,
                          AppointmentRepository appointmentRepository,
                          AppointmentServiceItemRepository appointmentServiceItemRepository,
                          ShopService shopService,
                          OwnershipValidator ownershipValidator,
                          NotificationService notificationService,
                          ReceiptPdfGenerator pdfGenerator,
                          JavaMailSender mailSender,
                          Clock clock,
                          @Value("${app.password-reset.from-email:no-reply@smartslot.local}") String fromEmail,
                          @Value("${app.currency:INR}") String defaultCurrency) {
        this.receiptRepository = receiptRepository;
        this.itemRepository = itemRepository;
        this.paymentRepository = paymentRepository;
        this.appointmentRepository = appointmentRepository;
        this.appointmentServiceItemRepository = appointmentServiceItemRepository;
        this.shopService = shopService;
        this.ownershipValidator = ownershipValidator;
        this.notificationService = notificationService;
        this.pdfGenerator = pdfGenerator;
        this.mailSender = mailSender;
        this.clock = clock;
        this.fromEmail = fromEmail;
        this.defaultCurrency = defaultCurrency;
    }

    /**
     * Called when an employee clicks "Complete & Send to Owner for Billing".
     * Auto-populates a PENDING_BILL receipt from appointment services and notifies the shop owner.
     */
    @Transactional
    public ReceiptResponse createDraftForOwner(Appointment appt, String forwardedByName) {
        Optional<Receipt> existing = receiptRepository.findByAppointmentId(appt.getId());
        if (existing.isPresent()) {
            Receipt r = existing.get();
            if (r.getPaymentStatus() == PaymentStatus.PENDING_BILL && !r.isForwardedToOwner()) {
                r.setForwardedToOwner(true);
                r.setForwardedAt(clock.instant());
                r = receiptRepository.save(r);
            }
            return toResponse(r);
        }

        Receipt draft = createBaseReceiptWithServices(appt);
        draft.setForwardedToOwner(true);
        draft.setForwardedAt(clock.instant());
        draft.setPaymentStatus(PaymentStatus.PENDING_BILL);
        draft = receiptRepository.save(draft);

        notificationService.notifyUser(
                appt.getShop().getOwner(),
                NotificationType.BILLING_REQUESTED,
                "Bill Ready to Generate",
                forwardedByName + " completed booking #" + appt.getBookingReference()
                        + " (" + draft.getCustomerName() + ") and forwarded it to you for billing.",
                "RECEIPT",
                draft.getId()
        );
        return toResponse(draft);
    }

    /**
     * Issues (or updates a pending/partially-paid) receipt for an appointment.
     * Validates additional charges, discount (amount or percentage), and optional initial payment.
     */
    @Transactional
    public ReceiptResponse issueOrUpdateReceipt(Appointment appt,
                                                IssueReceiptRequest req,
                                                String issuedByName,
                                                String issuedByRole) {
        if (appt.getStatus() != AppointmentStatus.COMPLETED) {
            throw new BadRequestException("Complete the appointment before generating a receipt.");
        }

        Receipt receipt = receiptRepository.findByAppointmentId(appt.getId())
                .orElseGet(() -> createBaseReceiptWithServices(appt));

        // Ensure service items exist
        List<ReceiptItem> existingItems = itemRepository.findByReceiptIdOrderBySortOrderAsc(receipt.getId());
        boolean hasServiceItems = existingItems.stream().anyMatch(i -> i.getItemType() == ReceiptItemType.SERVICE);
        if (!hasServiceItems) {
            populateServiceItems(receipt, appt);
            existingItems = itemRepository.findByReceiptIdOrderBySortOrderAsc(receipt.getId());
        }

        BigDecimal subtotal = existingItems.stream()
                .filter(i -> i.getItemType() == ReceiptItemType.SERVICE)
                .map(ReceiptItem::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        // Replace additional charges cleanly
        itemRepository.deleteChargesByReceiptId(receipt.getId());
        BigDecimal chargesTotal = BigDecimal.ZERO;
        int sortOrder = existingItems.size() + 1;
        if (req.additionalCharges() != null) {
            for (AdditionalChargeInput charge : req.additionalCharges()) {
                if (charge == null) continue;
                String label = charge.label() != null ? charge.label().trim() : "";
                if (label.isEmpty()) {
                    throw new BadRequestException("Each additional charge must have a description.");
                }
                BigDecimal amt = scale(charge.amount());
                if (amt.compareTo(BigDecimal.ZERO) < 0) {
                    throw new BadRequestException("Additional charge amount cannot be negative.");
                }
                if (amt.compareTo(BigDecimal.ZERO) > 0) {
                    itemRepository.save(new ReceiptItem(receipt, ReceiptItemType.CHARGE, label, 1, amt, amt, sortOrder++));
                    chargesTotal = chargesTotal.add(amt);
                }
            }
        }
        chargesTotal = scale(chargesTotal);

        // Validate discount
        DiscountType discountType = req.discountType() != null ? req.discountType() : DiscountType.AMOUNT;
        BigDecimal discountValue = scale(req.discountValue());
        if (discountValue.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Discount cannot be negative.");
        }
        BigDecimal grossTotal = subtotal.add(chargesTotal);
        BigDecimal discountAmount;
        if (discountType == DiscountType.PERCENT) {
            if (discountValue.compareTo(BigDecimal.valueOf(100)) > 0) {
                throw new BadRequestException("Percentage discount cannot exceed 100%.");
            }
            discountAmount = grossTotal.multiply(discountValue)
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } else {
            discountAmount = discountValue;
            if (discountAmount.compareTo(grossTotal) > 0) {
                throw new BadRequestException("Discount amount cannot exceed subtotal plus additional charges.");
            }
        }

        BigDecimal totalAmount = scale(grossTotal.subtract(discountAmount));
        BigDecimal alreadyPaid = scale(receipt.getAmountPaid());
        if (totalAmount.compareTo(alreadyPaid) < 0) {
            throw new BadRequestException("Updated total cannot be less than the amount already paid (" + alreadyPaid + ").");
        }

        receipt.setSubtotal(subtotal);
        receipt.setAdditionalChargesTotal(chargesTotal);
        receipt.setDiscountType(discountType);
        receipt.setDiscountValue(discountValue);
        receipt.setDiscountAmount(discountAmount);
        receipt.setDiscountReason(blankToNull(req.discountReason()));
        receipt.setTotalAmount(totalAmount);
        receipt.setNotes(blankToNull(req.notes()));

        Instant now = clock.instant();
        if (receipt.getIssuedAt() == null) {
            receipt.setIssuedAt(now);
            receipt.setIssuedByName(issuedByName);
            receipt.setIssuedByRole(issuedByRole);
        }

        // Optional payment recorded together with issuing the bill
        BigDecimal initialPayment = scale(req.initialPaymentAmount());
        BigDecimal remainingBeforePayment = scale(totalAmount.subtract(alreadyPaid));
        if (initialPayment.compareTo(BigDecimal.ZERO) > 0) {
            if (req.paymentMethod() == null) {
                throw new BadRequestException("Select a payment method (Cash, UPI, Card, or Other).");
            }
            if (initialPayment.compareTo(remainingBeforePayment) > 0) {
                throw new BadRequestException("Payment amount cannot exceed balance due (" + remainingBeforePayment + ").");
            }
            paymentRepository.save(new ReceiptPayment(
                    receipt,
                    initialPayment,
                    req.paymentMethod(),
                    blankToNull(req.paymentReference()),
                    issuedByName,
                    issuedByRole,
                    now
            ));
            alreadyPaid = scale(alreadyPaid.add(initialPayment));
        }

        BigDecimal balanceDue = scale(totalAmount.subtract(alreadyPaid));
        receipt.setAmountPaid(alreadyPaid);
        receipt.setBalanceDue(balanceDue);
        receipt.setPaymentStatus(computeStatus(totalAmount, alreadyPaid));

        boolean shouldShare = Boolean.TRUE.equals(req.shareWithCustomer()) || req.shareWithCustomer() == null;
        if (shouldShare) {
            receipt.setSharedAt(now);
        }
        receipt = receiptRepository.save(receipt);

        ReceiptResponse response = toResponse(receipt);
        if (shouldShare) {
            notifyCustomerReceipt(receipt, response);
        }
        if ("EMPLOYEE".equalsIgnoreCase(issuedByRole)) {
            notificationService.notifyUser(
                    appt.getShop().getOwner(),
                    NotificationType.RECEIPT_GENERATED,
                    "Bill Generated by Staff",
                    issuedByName + " completed & billed #" + appt.getBookingReference()
                            + " (" + receipt.getReceiptNumber() + ") — Total: "
                            + formatSimpleMoney(receipt.getTotalAmount(), receipt.getCurrency())
                            + " (" + receipt.getPaymentStatus() + ").",
                    "RECEIPT",
                    receipt.getId()
            );
        }

        return response;
    }

    @Transactional
    public ReceiptResponse issueForOwner(UserPrincipal ownerPrincipal, UUID appointmentId, IssueReceiptRequest req) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        ownershipValidator.requireOwnerOrAdmin(ownerPrincipal, appt.getShop().getOwner().getId(), "appointment");
        String actorName = appt.getShop().getOwner().getFullName();
        return issueOrUpdateReceipt(appt, req, actorName, "SHOP_OWNER");
    }

    @Transactional
    public ReceiptResponse recordPaymentForOwner(UserPrincipal ownerPrincipal, UUID receiptId, RecordPaymentRequest req) {
        Receipt receipt = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        ownershipValidator.requireOwnerOrAdmin(ownerPrincipal, receipt.getShop().getOwner().getId(), "receipt");
        return recordPaymentInternal(receipt, req, receipt.getShop().getOwner().getFullName(), "SHOP_OWNER");
    }

    @Transactional
    public ReceiptResponse recordPaymentInternal(Receipt receipt,
                                                 RecordPaymentRequest req,
                                                 String actorName,
                                                 String actorRole) {
        if (receipt.getPaymentStatus() == PaymentStatus.PENDING_BILL) {
            throw new BadRequestException("Generate the bill first before recording a payment.");
        }
        BigDecimal amt = scale(req.amount());
        if (amt.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Payment amount must be greater than zero.");
        }
        BigDecimal currentBalance = scale(receipt.getBalanceDue());
        if (amt.compareTo(currentBalance) > 0) {
            throw new BadRequestException("Payment cannot exceed balance due (" + currentBalance + ").");
        }
        PaymentMethod method = req.paymentMethod();
        if (method == null) {
            throw new BadRequestException("Payment method is required.");
        }

        paymentRepository.save(new ReceiptPayment(
                receipt, amt, method, blankToNull(req.referenceNote()), actorName, actorRole, clock.instant()
        ));

        BigDecimal newPaid = scale(receipt.getAmountPaid().add(amt));
        BigDecimal newBalance = scale(receipt.getTotalAmount().subtract(newPaid));
        receipt.setAmountPaid(newPaid);
        receipt.setBalanceDue(newBalance);
        receipt.setPaymentStatus(computeStatus(receipt.getTotalAmount(), newPaid));
        receipt = receiptRepository.save(receipt);

        if (receipt.getCustomer() != null) {
            String msg = "Payment of " + formatSimpleMoney(amt, receipt.getCurrency()) + " via " + method
                    + " recorded for receipt " + receipt.getReceiptNumber() + ". Balance due: "
                    + formatSimpleMoney(newBalance, receipt.getCurrency()) + ".";
            notificationService.notifyUser(
                    receipt.getCustomer(),
                    NotificationType.PAYMENT_RECORDED,
                    "Payment Recorded",
                    msg,
                    "RECEIPT",
                    receipt.getId()
            );
        }
        return toResponse(receipt);
    }

    @Transactional
    public ReceiptResponse shareForOwner(UserPrincipal ownerPrincipal, UUID receiptId) {
        Receipt receipt = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        ownershipValidator.requireOwnerOrAdmin(ownerPrincipal, receipt.getShop().getOwner().getId(), "receipt");
        if (receipt.getPaymentStatus() == PaymentStatus.PENDING_BILL) {
            throw new BadRequestException("Generate the bill before sharing it with the customer.");
        }
        receipt.setSharedAt(clock.instant());
        receipt = receiptRepository.save(receipt);
        ReceiptResponse res = toResponse(receipt);
        notifyCustomerReceipt(receipt, res);
        return res;
    }

    @Transactional(readOnly = true)
    public OwnerReceiptsPageResponse listOwnerReceipts(UserPrincipal ownerPrincipal,
                                                       UUID shopId,
                                                       PaymentStatus status,
                                                       String q,
                                                       String range,
                                                       LocalDate from,
                                                       LocalDate to,
                                                       Pageable pageable) {
        Shop shop = shopService.requireOwnedShop(ownerPrincipal, shopId);
        Instant[] bounds = resolveDateBounds(shop, range, from, to);
        Instant start = bounds[0];
        Instant end = bounds[1];

        String trimmed = q != null ? q.trim().toLowerCase() : "";
        Page<Receipt> page = trimmed.isEmpty()
                ? receiptRepository.findByShopAndOptionalStatus(shop.getId(), status, start, end, pageable)
                : receiptRepository.searchByShop(shop.getId(), status, start, end, "%" + trimmed + "%", pageable);

        PageResponse<ReceiptResponse> pageRes = PageResponse.from(page.map(this::toResponse));
        return new OwnerReceiptsPageResponse(
                pageRes,
                scale(receiptRepository.sumTotalBilledByShop(shop.getId(), start, end)),
                scale(receiptRepository.sumCollectedByShop(shop.getId(), start, end)),
                scale(receiptRepository.sumPendingBalanceByShop(shop.getId(), start, end)),
                receiptRepository.countPendingBillsByShop(shop.getId(), start, end)
        );
    }

    private Instant[] resolveDateBounds(Shop shop, String range, LocalDate from, LocalDate to) {
        ZoneId zone = ZoneId.of(shop.getTimezone() != null ? shop.getTimezone() : "Asia/Kolkata");
        Instant minBound = Instant.EPOCH;
        Instant maxBound = Instant.parse("2100-01-01T00:00:00Z");

        // Explicit custom date range takes priority when either from or to is provided
        if (from != null || to != null) {
            if (from != null && to != null && from.isAfter(to)) {
                throw new BadRequestException("'From' date cannot be after 'To' date.");
            }
            Instant start = from != null ? from.atStartOfDay(zone).toInstant() : minBound;
            Instant end = to != null ? to.plusDays(1).atStartOfDay(zone).toInstant() : maxBound;
            return new Instant[]{start, end};
        }

        String normalized = range == null ? "" : range.trim().toUpperCase();
        LocalDate today = clock.instant().atZone(zone).toLocalDate();
        return switch (normalized) {
            case "TODAY" -> new Instant[]{
                    today.atStartOfDay(zone).toInstant(),
                    today.plusDays(1).atStartOfDay(zone).toInstant()
            };
            case "WEEK" -> {
                LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                yield new Instant[]{
                        weekStart.atStartOfDay(zone).toInstant(),
                        today.plusDays(1).atStartOfDay(zone).toInstant()
                };
            }
            case "MONTH" -> {
                LocalDate monthStart = today.withDayOfMonth(1);
                yield new Instant[]{
                        monthStart.atStartOfDay(zone).toInstant(),
                        today.plusDays(1).atStartOfDay(zone).toInstant()
                };
            }
            default -> new Instant[]{minBound, maxBound};
        };
    }

    @Transactional(readOnly = true)
    public PageResponse<ReceiptResponse> listCustomerReceipts(UserPrincipal customerPrincipal, Pageable pageable) {
        Page<Receipt> page = receiptRepository.findByCustomerIdOrderByCreatedAtDesc(customerPrincipal.getId(), pageable);
        return PageResponse.from(page.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public ReceiptResponse getByIdForOwner(UserPrincipal ownerPrincipal, UUID receiptId) {
        Receipt receipt = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        ownershipValidator.requireOwnerOrAdmin(ownerPrincipal, receipt.getShop().getOwner().getId(), "receipt");
        return toResponse(receipt);
    }

    @Transactional(readOnly = true)
    public Optional<ReceiptResponse> getByAppointmentForOwner(UserPrincipal ownerPrincipal, UUID appointmentId) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        ownershipValidator.requireOwnerOrAdmin(ownerPrincipal, appt.getShop().getOwner().getId(), "appointment");
        return receiptRepository.findByAppointmentId(appointmentId).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public ReceiptResponse getByIdForCustomer(UserPrincipal customerPrincipal, UUID receiptId) {
        Receipt receipt = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        if (receipt.getCustomer() == null || !receipt.getCustomer().getId().equals(customerPrincipal.getId())) {
            throw new ForbiddenException("You do not have permission to view this receipt.");
        }
        return toResponse(receipt);
    }

    @Transactional(readOnly = true)
    public Optional<ReceiptResponse> getByAppointmentForCustomer(UserPrincipal customerPrincipal, UUID appointmentId) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        if (appt.getCustomer() == null || !appt.getCustomer().getId().equals(customerPrincipal.getId())) {
            throw new ForbiddenException("You do not have permission to view this receipt.");
        }
        return receiptRepository.findByAppointmentId(appointmentId).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Optional<ReceiptResponse> getByAppointmentIdInternal(UUID appointmentId) {
        return receiptRepository.findByAppointmentId(appointmentId).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public ReceiptResponse getPublicByShareToken(String shareToken) {
        Receipt receipt = receiptRepository.findByShareToken(shareToken.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        return maskPii(toResponse(receipt));
    }

    @Transactional
    public ReceiptResponse regenerateShareTokenForOwner(UserPrincipal ownerPrincipal, UUID receiptId) {
        Receipt receipt = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        ownershipValidator.requireOwnerOrAdmin(ownerPrincipal, receipt.getShop().getOwner().getId(), "receipt");
        receipt.setShareToken(TokenHashUtil.generateOpaqueToken(24));
        receipt = receiptRepository.save(receipt);
        return toResponse(receipt);
    }

    private ReceiptResponse maskPii(ReceiptResponse r) {
        return new ReceiptResponse(
                r.id(), r.receiptNumber(), r.shareToken(), r.appointmentId(), r.bookingReference(),
                r.appointmentStartTime(), r.shopId(), r.shopName(), r.shopAddress(), r.shopPhone(),
                r.shopTimezone(), r.employeeName(), r.customerName(),
                maskEmail(r.customerEmail()), maskPhone(r.customerPhone()),
                r.items(), r.payments(), r.subtotal(), r.discountType(), r.discountValue(),
                r.discountAmount(), r.discountReason(), r.additionalChargesTotal(), r.totalAmount(),
                r.amountPaid(), r.balanceDue(), r.paymentStatus(), r.currency(), r.notes(),
                r.issuedByName(), r.issuedByRole(), r.issuedAt(), r.forwardedToOwner(),
                r.forwardedAt(), r.sharedAt(), r.createdAt()
        );
    }

    private String maskEmail(String email) {
        if (email == null || email.isBlank()) return null;
        int at = email.indexOf('@');
        if (at <= 1) return "***" + (at >= 0 ? email.substring(at) : "");
        return email.charAt(0) + "***" + email.substring(at);
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) return null;
        String trimmed = phone.trim();
        if (trimmed.length() <= 4) return "****";
        return "*".repeat(Math.max(4, trimmed.length() - 4)) + trimmed.substring(trimmed.length() - 4);
    }

    @Transactional(readOnly = true)
    public byte[] generatePdfForOwner(UserPrincipal ownerPrincipal, UUID receiptId) {
        return pdfGenerator.generate(getByIdForOwner(ownerPrincipal, receiptId));
    }

    @Transactional(readOnly = true)
    public byte[] generatePdfForCustomer(UserPrincipal customerPrincipal, UUID receiptId) {
        return pdfGenerator.generate(getByIdForCustomer(customerPrincipal, receiptId));
    }

    @Transactional(readOnly = true)
    public byte[] generatePdfPublic(String shareToken) {
        return pdfGenerator.generate(getPublicByShareToken(shareToken));
    }

    @Transactional(readOnly = true)
    public byte[] generatePdfInternal(ReceiptResponse receipt) {
        return pdfGenerator.generate(receipt);
    }

    @Transactional(readOnly = true)
    public Map<UUID, Receipt> findMapByAppointmentIds(Collection<UUID> appointmentIds) {
        if (appointmentIds == null || appointmentIds.isEmpty()) return Map.of();
        Map<UUID, Receipt> map = new HashMap<>();
        for (Receipt r : receiptRepository.findByAppointmentIdIn(appointmentIds)) {
            map.put(r.getAppointment().getId(), r);
        }
        return map;
    }

    private Receipt createBaseReceiptWithServices(Appointment appt) {
        String customerName = appt.getCustomer() != null
                ? appt.getCustomer().getFullName()
                : (appt.getGuestName() != null && !appt.getGuestName().isBlank() ? appt.getGuestName() : "Guest Customer");
        String customerEmail = appt.getCustomer() != null ? appt.getCustomer().getEmail() : appt.getGuestEmail();
        String customerPhone = appt.getCustomer() != null ? appt.getCustomer().getPhone() : appt.getGuestPhone();

        Receipt receipt = new Receipt(
                generateUniqueReceiptNumber(appt.getShop()),
                TokenHashUtil.generateOpaqueToken(16),
                appt,
                appt.getShop(),
                appt.getEmployee(),
                appt.getCustomer(),
                customerName,
                customerEmail,
                customerPhone,
                scale(appt.getPriceSnapshot()),
                defaultCurrency
        );
        receipt = receiptRepository.save(receipt);
        populateServiceItems(receipt, appt);
        return receipt;
    }

    private void populateServiceItems(Receipt receipt, Appointment appt) {
        List<AppointmentServiceItem> svcItems = appointmentServiceItemRepository
                .findByAppointmentIdOrderBySortOrderAsc(appt.getId());
        BigDecimal subtotal = BigDecimal.ZERO;
        if (svcItems.isEmpty()) {
            BigDecimal price = scale(appt.getPriceSnapshot());
            itemRepository.save(new ReceiptItem(
                    receipt, ReceiptItemType.SERVICE, appt.getService().getName(), 1, price, price, 0
            ));
            subtotal = price;
        } else {
            int idx = 0;
            for (AppointmentServiceItem si : svcItems) {
                BigDecimal price = scale(si.getPriceSnapshot());
                itemRepository.save(new ReceiptItem(
                        receipt, ReceiptItemType.SERVICE, si.getServiceNameSnapshot(), 1, price, price, idx++
                ));
                subtotal = subtotal.add(price);
            }
        }
        receipt.setSubtotal(scale(subtotal));
        receipt.setTotalAmount(scale(subtotal));
        receipt.setBalanceDue(scale(subtotal.subtract(receipt.getAmountPaid())));
        receiptRepository.save(receipt);
    }

    private void notifyCustomerReceipt(Receipt receipt, ReceiptResponse response) {
        String title = "Digital Receipt " + receipt.getReceiptNumber();
        String summary = "Your receipt from " + receipt.getShop().getName()
                + " is ready. Total: " + formatSimpleMoney(receipt.getTotalAmount(), receipt.getCurrency())
                + ", Paid: " + formatSimpleMoney(receipt.getAmountPaid(), receipt.getCurrency())
                + ", Balance: " + formatSimpleMoney(receipt.getBalanceDue(), receipt.getCurrency())
                + " (" + receipt.getPaymentStatus() + ").";
        if (receipt.getCustomer() != null) {
            notificationService.notifyUser(
                    receipt.getCustomer(),
                    NotificationType.RECEIPT_GENERATED,
                    title,
                    summary,
                    "RECEIPT",
                    receipt.getId()
            );
        } else if (receipt.getCustomerEmail() != null && !receipt.getCustomerEmail().isBlank()) {
            // Walk-in guest email (not tied to a user account)
            try {
                SimpleMailMessage mail = new SimpleMailMessage();
                mail.setFrom(fromEmail);
                mail.setTo(receipt.getCustomerEmail());
                mail.setSubject("SmartSlot — " + title);
                mail.setText("Hi " + receipt.getCustomerName() + ",\n\n" + summary
                        + "\nBooking Ref: #" + response.bookingReference()
                        + "\n\nThank you for visiting " + receipt.getShop().getName() + "!");
                mailSender.send(mail);
            } catch (MailException ex) {
                log.warn("Could not email walk-in receipt {} to {}: {}",
                        receipt.getReceiptNumber(), receipt.getCustomerEmail(), ex.getMessage());
            }
        }
    }

    public ReceiptResponse toResponse(Receipt r) {
        List<ReceiptItemResponse> items = itemRepository.findByReceiptIdOrderBySortOrderAsc(r.getId())
                .stream()
                .map(i -> new ReceiptItemResponse(
                        i.getId(), i.getItemType(), i.getLabel(), i.getQuantity(), i.getUnitPrice(), i.getLineTotal()))
                .toList();
        List<ReceiptPaymentResponse> payments = paymentRepository.findByReceiptIdOrderByPaidAtDesc(r.getId())
                .stream()
                .map(p -> new ReceiptPaymentResponse(
                        p.getId(), p.getAmount(), p.getPaymentMethod(), p.getReferenceNote(),
                        p.getRecordedByName(), p.getRecordedByRole(), p.getPaidAt()))
                .toList();

        Shop shop = r.getShop();
        Appointment appt = r.getAppointment();
        return new ReceiptResponse(
                r.getId(),
                r.getReceiptNumber(),
                r.getShareToken(),
                appt.getId(),
                appt.getBookingReference(),
                appt.getStartTime(),
                shop.getId(),
                shop.getName(),
                formatShopAddress(shop),
                shop.getPhone(),
                shop.getTimezone(),
                r.getEmployee() != null ? r.getEmployee().getFullName() : null,
                r.getCustomerName(),
                r.getCustomerEmail(),
                r.getCustomerPhone(),
                items,
                payments,
                r.getSubtotal(),
                r.getDiscountType(),
                r.getDiscountValue(),
                r.getDiscountAmount(),
                r.getDiscountReason(),
                r.getAdditionalChargesTotal(),
                r.getTotalAmount(),
                r.getAmountPaid(),
                r.getBalanceDue(),
                r.getPaymentStatus(),
                r.getCurrency(),
                r.getNotes(),
                r.getIssuedByName(),
                r.getIssuedByRole(),
                r.getIssuedAt(),
                r.isForwardedToOwner(),
                r.getForwardedAt(),
                r.getSharedAt(),
                r.getCreatedAt()
        );
    }

    private PaymentStatus computeStatus(BigDecimal total, BigDecimal paid) {
        if (total.compareTo(BigDecimal.ZERO) == 0 || paid.compareTo(total) >= 0) {
            return PaymentStatus.PAID;
        }
        if (paid.compareTo(BigDecimal.ZERO) > 0) {
            return PaymentStatus.PARTIALLY_PAID;
        }
        return PaymentStatus.UNPAID;
    }

    private String generateUniqueReceiptNumber(Shop shop) {
        ZoneId zone = ZoneId.of(shop.getTimezone() != null ? shop.getTimezone() : "Asia/Kolkata");
        String datePart = RCP_DATE_FMT.format(clock.instant().atZone(zone));
        for (int attempt = 0; attempt < 15; attempt++) {
            StringBuilder suffix = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                suffix.append(REF_CHARS.charAt(RANDOM.nextInt(REF_CHARS.length())));
            }
            String candidate = "RCP-" + datePart + "-" + suffix;
            if (!receiptRepository.existsByReceiptNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate unique receipt number");
    }

    private BigDecimal scale(BigDecimal val) {
        return (val == null ? BigDecimal.ZERO : val).setScale(2, RoundingMode.HALF_UP);
    }

    private String formatSimpleMoney(BigDecimal amt, String currency) {
        String prefix = "INR".equalsIgnoreCase(currency) ? "Rs. " : currency + " ";
        return prefix + scale(amt).toPlainString();
    }

    private String formatShopAddress(Shop shop) {
        List<String> parts = new ArrayList<>();
        if (shop.getAddressLine() != null && !shop.getAddressLine().isBlank()) parts.add(shop.getAddressLine().trim());
        if (shop.getArea() != null && !shop.getArea().isBlank()) parts.add(shop.getArea().trim());
        if (shop.getCity() != null && !shop.getCity().isBlank()) parts.add(shop.getCity().trim());
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private String blankToNull(String s) {
        if (s == null || s.isBlank()) return null;
        return s.trim();
    }
}
