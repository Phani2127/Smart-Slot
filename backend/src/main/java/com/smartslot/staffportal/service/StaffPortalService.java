package com.smartslot.staffportal.service;

import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.AppointmentServiceItem;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.entity.AppointmentStatusHistory;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.appointment.repository.AppointmentServiceItemRepository;
import com.smartslot.appointment.repository.AppointmentStatusHistoryRepository;
import com.smartslot.appointment.service.AppointmentService;
import com.smartslot.common.util.DevOtpHelper;
import com.smartslot.common.util.TokenHashUtil;
import com.smartslot.employee.entity.Employee;
import com.smartslot.employee.repository.EmployeeRepository;
import com.smartslot.exception.AppException;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.exception.UnauthorizedException;
import org.springframework.http.HttpStatus;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.receipt.dto.IssueReceiptRequest;
import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.receipt.service.ReceiptService;
import com.smartslot.shop.entity.Shop;
import com.smartslot.staffportal.dto.StaffAppointmentsResponse;
import com.smartslot.staffportal.dto.StaffCompleteAndBillResponse;
import com.smartslot.staffportal.dto.StaffOtpSendResponse;
import com.smartslot.staffportal.dto.StaffPortalInfoResponse;
import com.smartslot.staffportal.entity.EmployeeOtp;
import com.smartslot.staffportal.entity.EmployeeSession;
import com.smartslot.staffportal.repository.EmployeeOtpRepository;
import com.smartslot.staffportal.repository.EmployeeSessionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class StaffPortalService {

    public static final int OTP_TTL_MINUTES = 10;
    public static final int OTP_RESEND_COOLDOWN_SECONDS = 60;
    public static final int SESSION_TTL_HOURS = 12;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int OPAQUE_TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmployeeRepository employeeRepository;
    private final EmployeeOtpRepository otpRepository;
    private final EmployeeSessionRepository sessionRepository;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentServiceItemRepository serviceItemRepository;
    private final AppointmentStatusHistoryRepository historyRepository;
    private final AppointmentService appointmentService;
    private final NotificationService notificationService;
    private final ReceiptService receiptService;
    private final StaffOtpEmailService otpEmailService;
    private final DevOtpHelper devOtpHelper;
    private final Clock clock;

    public StaffPortalService(EmployeeRepository employeeRepository,
                              EmployeeOtpRepository otpRepository,
                              EmployeeSessionRepository sessionRepository,
                              AppointmentRepository appointmentRepository,
                              AppointmentServiceItemRepository serviceItemRepository,
                              AppointmentStatusHistoryRepository historyRepository,
                              AppointmentService appointmentService,
                              NotificationService notificationService,
                              ReceiptService receiptService,
                              StaffOtpEmailService otpEmailService,
                              DevOtpHelper devOtpHelper,
                              Clock clock) {
        this.employeeRepository = employeeRepository;
        this.otpRepository = otpRepository;
        this.sessionRepository = sessionRepository;
        this.appointmentRepository = appointmentRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.historyRepository = historyRepository;
        this.appointmentService = appointmentService;
        this.notificationService = notificationService;
        this.receiptService = receiptService;
        this.otpEmailService = otpEmailService;
        this.devOtpHelper = devOtpHelper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public StaffPortalInfoResponse getPortalInfo(String portalToken, String rawSessionToken) {
        Employee emp = requireActiveEmployeeByToken(portalToken);
        Shop shop = emp.getShop();
        boolean authenticated = isSessionValidForEmployee(emp.getId(), rawSessionToken);
        boolean hasEmpEmail = emp.getEmail() != null && !emp.getEmail().isBlank();
        String ownerEmail = shop.getOwner() != null ? shop.getOwner().getEmail() : null;

        return new StaffPortalInfoResponse(
                emp.getId(),
                emp.getFullName(),
                emp.getTitle(),
                shop.getName(),
                shop.getCategory() != null ? shop.getCategory().getName() : null,
                shop.getArea(),
                shop.getCity(),
                hasEmpEmail,
                authenticated && hasEmpEmail ? StaffOtpEmailService.maskEmail(emp.getEmail()) : null,
                authenticated ? StaffOtpEmailService.maskEmail(ownerEmail) : null,
                authenticated
        );
    }

    @Transactional
    public StaffOtpSendResponse sendOtp(String portalToken) {
        Employee emp = requireActiveEmployeeByToken(portalToken);
        Shop shop = emp.getShop();
        Instant now = clock.instant();

        // Enforce 60-second per-employee resend cooldown to stop OTP spam and brute-force resets
        otpRepository.findTopByEmployeeIdOrderByCreatedAtDesc(emp.getId()).ifPresent(lastOtp -> {
            long elapsedSeconds = Duration.between(lastOtp.getCreatedAt(), now).getSeconds();
            if (elapsedSeconds < OTP_RESEND_COOLDOWN_SECONDS) {
                long wait = OTP_RESEND_COOLDOWN_SECONDS - elapsedSeconds;
                throw new AppException(HttpStatus.TOO_MANY_REQUESTS,
                        "Please wait " + wait + " seconds before requesting another OTP.");
            }
        });

        // Invalidate any previous unused OTPs for this employee
        otpRepository.invalidateAllActiveByEmployeeId(emp.getId(), now);

        String otpCode = String.format("%06d", RANDOM.nextInt(1_000_000));
        String codeHash = TokenHashUtil.sha256Hex(otpCode);
        otpRepository.save(new EmployeeOtp(
                emp,
                codeHash,
                now.plus(Duration.ofMinutes(OTP_TTL_MINUTES)),
                now
        ));

        String ownerEmail = shop.getOwner() != null ? shop.getOwner().getEmail() : null;
        List<String> sentMasked = otpEmailService.sendOtp(
                emp.getFullName(),
                shop.getName(),
                emp.getEmail(),
                ownerEmail,
                otpCode,
                OTP_TTL_MINUTES
        );
        if (sentMasked.isEmpty()) {
            throw new BadRequestException("No email address found for this employee or shop owner.");
        }

        return new StaffOtpSendResponse(
                "OTP sent to " + String.join(" and ", sentMasked) + ".",
                sentMasked,
                OTP_TTL_MINUTES,
                devOtpHelper.exposeIfAllowed(otpCode)
        );
    }

    /**
     * Verifies the 6-digit OTP and returns a fresh opaque session token for the HttpOnly cookie.
     */
    @Transactional
    public String verifyOtp(String portalToken, String otp) {
        Employee emp = requireActiveEmployeeByToken(portalToken);
        Instant now = clock.instant();

        EmployeeOtp activeOtp = otpRepository
                .findTopByEmployeeIdAndUsedAtIsNullOrderByCreatedAtDesc(emp.getId())
                .orElseThrow(() -> new BadRequestException("No active OTP found. Please request a new OTP."));

        if (activeOtp.isExpired(now)) {
            activeOtp.setUsedAt(now);
            otpRepository.save(activeOtp);
            throw new BadRequestException("This OTP has expired. Please request a new one.");
        }
        if (activeOtp.getAttempts() >= MAX_OTP_ATTEMPTS) {
            activeOtp.setUsedAt(now);
            otpRepository.save(activeOtp);
            throw new BadRequestException("Too many wrong attempts. Please request a new OTP.");
        }

        String submittedHash = TokenHashUtil.sha256Hex(otp.trim());
        if (!submittedHash.equals(activeOtp.getCodeHash())) {
            activeOtp.incrementAttempts();
            if (activeOtp.getAttempts() >= MAX_OTP_ATTEMPTS) {
                activeOtp.setUsedAt(now);
            }
            otpRepository.save(activeOtp);
            int remaining = Math.max(0, MAX_OTP_ATTEMPTS - activeOtp.getAttempts());
            throw new BadRequestException(
                    remaining > 0
                            ? "Invalid OTP. " + remaining + " attempt(s) remaining."
                            : "Invalid OTP. Too many attempts — please request a new OTP."
            );
        }

        activeOtp.setUsedAt(now);
        otpRepository.save(activeOtp);

        String rawSessionToken = TokenHashUtil.generateOpaqueToken(OPAQUE_TOKEN_BYTES);
        String sessionHash = TokenHashUtil.sha256Hex(rawSessionToken);
        sessionRepository.save(new EmployeeSession(
                emp,
                sessionHash,
                now.plus(Duration.ofHours(SESSION_TTL_HOURS)),
                now
        ));
        return rawSessionToken;
    }

    @Transactional
    public void logout(String rawSessionToken) {
        if (rawSessionToken == null || rawSessionToken.isBlank()) return;
        String hash = TokenHashUtil.sha256Hex(rawSessionToken.trim());
        sessionRepository.findByTokenHash(hash).ifPresent(session -> {
            if (!session.isRevoked()) {
                session.setRevokedAt(clock.instant());
                sessionRepository.save(session);
            }
        });
    }

    @Transactional(readOnly = true)
    public StaffAppointmentsResponse listMyAppointments(String portalToken, String rawSessionToken) {
        Employee emp = requireAuthenticatedEmployee(portalToken, rawSessionToken);

        List<Appointment> upcoming = appointmentRepository.findUpcomingForEmployee(emp.getId());
        List<Appointment> history = appointmentRepository.findHistoryForEmployee(emp.getId(), PageRequest.of(0, 50));

        return new StaffAppointmentsResponse(
                mapBatch(upcoming),
                mapBatch(history)
        );
    }

    @Transactional
    public AppointmentResponse completeAppointment(String portalToken,
                                                   String rawSessionToken,
                                                   UUID appointmentId,
                                                   String note) {
        Employee emp = requireAuthenticatedEmployee(portalToken, rawSessionToken);
        Appointment appt = requireOwnedAppointment(emp, appointmentId);

        if (appt.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed appointments can be completed.");
        }

        // Employees may complete an appointment early if the customer arrived ahead of time
        appt.setStatus(AppointmentStatus.COMPLETED);
        appt = appointmentRepository.save(appt);

        String historyNote = (note != null && !note.isBlank())
                ? "Completed by " + emp.getFullName() + " (forwarded to owner for billing): " + note.trim()
                : "Completed by staff member " + emp.getFullName() + " and forwarded to owner for billing";
        historyRepository.save(new AppointmentStatusHistory(
                appt, AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED,
                appt.getStartTime(), appt.getStartTime(), emp.getShop().getOwner(), historyNote
        ));

        // Create PENDING_BILL draft receipt & notify owner so they can finalize the bill
        receiptService.createDraftForOwner(appt, emp.getFullName());

        if (appt.getCustomer() != null) {
            notificationService.notifyUser(
                    appt.getCustomer(),
                    NotificationType.BOOKING_COMPLETED,
                    "Appointment Completed",
                    "Your appointment " + appt.getBookingReference() + " with " + emp.getFullName()
                            + " at " + emp.getShop().getName() + " has been completed. Your receipt will be ready shortly.",
                    "APPOINTMENT",
                    appt.getId()
            );
        }

        return appointmentService.toResponse(appt);
    }

    @Transactional
    public StaffCompleteAndBillResponse completeAndBillAppointment(String portalToken,
                                                                   String rawSessionToken,
                                                                   UUID appointmentId,
                                                                   IssueReceiptRequest receiptRequest) {
        Employee emp = requireAuthenticatedEmployee(portalToken, rawSessionToken);
        Appointment appt = requireOwnedAppointment(emp, appointmentId);

        if (appt.getStatus() == AppointmentStatus.CONFIRMED) {
            // Employees may complete & bill an appointment early if the customer arrived ahead of time
            appt.setStatus(AppointmentStatus.COMPLETED);
            appt = appointmentRepository.save(appt);

            historyRepository.save(new AppointmentStatusHistory(
                    appt, AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED,
                    appt.getStartTime(), appt.getStartTime(), emp.getShop().getOwner(),
                    "Completed & billed directly by staff member " + emp.getFullName()
            ));

            if (appt.getCustomer() != null) {
                notificationService.notifyUser(
                        appt.getCustomer(),
                        NotificationType.BOOKING_COMPLETED,
                        "Appointment Completed",
                        "Your appointment " + appt.getBookingReference() + " with " + emp.getFullName()
                                + " at " + emp.getShop().getName() + " has been completed.",
                        "APPOINTMENT",
                        appt.getId()
                );
            }
        } else if (appt.getStatus() != AppointmentStatus.COMPLETED) {
            throw new BadRequestException("Only confirmed or completed appointments can be billed.");
        }

        ReceiptResponse receipt = receiptService.issueOrUpdateReceipt(
                appt, receiptRequest, emp.getFullName(), "EMPLOYEE");
        return new StaffCompleteAndBillResponse(appointmentService.toResponse(appt), receipt);
    }

    @Transactional(readOnly = true)
    public ReceiptResponse getAppointmentReceipt(String portalToken, String rawSessionToken, UUID appointmentId) {
        Employee emp = requireAuthenticatedEmployee(portalToken, rawSessionToken);
        Appointment appt = requireOwnedAppointment(emp, appointmentId);
        return receiptService.getByAppointmentIdInternal(appt.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No receipt generated for this appointment yet."));
    }

    @Transactional(readOnly = true)
    public byte[] getAppointmentReceiptPdf(String portalToken, String rawSessionToken, UUID appointmentId) {
        ReceiptResponse receipt = getAppointmentReceipt(portalToken, rawSessionToken, appointmentId);
        return receiptService.generatePdfInternal(receipt);
    }

    @Transactional
    public AppointmentResponse cancelAppointment(String portalToken,
                                                 String rawSessionToken,
                                                 UUID appointmentId,
                                                 String reason) {
        Employee emp = requireAuthenticatedEmployee(portalToken, rawSessionToken);
        Appointment appt = requireOwnedAppointment(emp, appointmentId);

        if (appt.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed appointments can be cancelled.");
        }

        String cleanReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Customer did not arrive / cancelled by " + emp.getFullName();
        appt.setStatus(AppointmentStatus.CANCELLED);
        appt.setCancellationReason(cleanReason);
        appt = appointmentRepository.save(appt);

        historyRepository.save(new AppointmentStatusHistory(
                appt, AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED,
                appt.getStartTime(), appt.getStartTime(), emp.getShop().getOwner(),
                "Cancelled by staff member " + emp.getFullName() + ": " + cleanReason
        ));

        if (appt.getCustomer() != null) {
            notificationService.notifyUser(
                    appt.getCustomer(),
                    NotificationType.BOOKING_CANCELLED,
                    "Appointment Cancelled",
                    "Your appointment " + appt.getBookingReference() + " at " + emp.getShop().getName()
                            + " was cancelled. Reason: " + cleanReason,
                    "APPOINTMENT",
                    appt.getId()
            );
        }
        notificationService.notifyUser(
                emp.getShop().getOwner(),
                NotificationType.BOOKING_CANCELLED,
                "Appointment Cancelled by Staff",
                emp.getFullName() + " cancelled booking #" + appt.getBookingReference() + ". Reason: " + cleanReason,
                "APPOINTMENT",
                appt.getId()
        );

        return appointmentService.toResponse(appt);
    }

    private Employee requireActiveEmployeeByToken(String portalToken) {
        if (portalToken == null || portalToken.isBlank()) {
            throw new ResourceNotFoundException("Invalid staff portal link");
        }
        Employee emp = employeeRepository.findByPortalToken(portalToken.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Invalid staff portal link"));
        if (!emp.isActive()) {
            throw new ForbiddenException("This staff profile is currently inactive.");
        }
        return emp;
    }

    private Employee requireAuthenticatedEmployee(String portalToken, String rawSessionToken) {
        Employee emp = requireActiveEmployeeByToken(portalToken);
        if (!isSessionValidForEmployee(emp.getId(), rawSessionToken)) {
            throw new UnauthorizedException("Please verify with OTP to access your appointments.");
        }
        return emp;
    }

    private boolean isSessionValidForEmployee(UUID employeeId, String rawSessionToken) {
        if (rawSessionToken == null || rawSessionToken.isBlank()) return false;
        String hash = TokenHashUtil.sha256Hex(rawSessionToken.trim());
        Instant now = clock.instant();
        return sessionRepository.findByTokenHash(hash)
                .filter(s -> !s.isRevoked() && !s.isExpired(now))
                .filter(s -> s.getEmployee().getId().equals(employeeId))
                .isPresent();
    }

    private Appointment requireOwnedAppointment(Employee emp, UUID appointmentId) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        if (!appt.getEmployee().getId().equals(emp.getId())) {
            throw new ForbiddenException("You can only manage appointments assigned to you.");
        }
        return appt;
    }

    private List<AppointmentResponse> mapBatch(List<Appointment> list) {
        if (list.isEmpty()) return List.of();
        List<UUID> ids = list.stream().map(Appointment::getId).toList();
        Map<UUID, List<AppointmentServiceItem>> byAppt = new HashMap<>();
        for (AppointmentServiceItem item : serviceItemRepository.findByAppointmentIdIn(ids)) {
            byAppt.computeIfAbsent(item.getAppointment().getId(), k -> new ArrayList<>()).add(item);
        }
        return list.stream()
                .map(a -> appointmentService.toResponse(a, byAppt.getOrDefault(a.getId(), List.of())))
                .toList();
    }
}
