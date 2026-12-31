package com.smartslot.receipt.service;

import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.appointment.repository.AppointmentServiceItemRepository;
import com.smartslot.exception.BadRequestException;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.receipt.entity.PaymentStatus;
import com.smartslot.receipt.entity.Receipt;
import com.smartslot.receipt.repository.ReceiptItemRepository;
import com.smartslot.receipt.repository.ReceiptPaymentRepository;
import com.smartslot.receipt.repository.ReceiptRepository;
import com.smartslot.security.OwnershipValidator;
import com.smartslot.security.UserPrincipal;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.entity.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mail.javamail.JavaMailSender;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReceiptDateFilterTest {

    @Mock private ReceiptRepository receiptRepository;
    @Mock private ReceiptItemRepository itemRepository;
    @Mock private ReceiptPaymentRepository paymentRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentServiceItemRepository appointmentServiceItemRepository;
    @Mock private ShopService shopService;
    @Mock private OwnershipValidator ownershipValidator;
    @Mock private NotificationService notificationService;
    @Mock private ReceiptPdfGenerator pdfGenerator;
    @Mock private JavaMailSender mailSender;
    @Mock private Shop shop;

    private ReceiptService receiptService;
    private UserPrincipal owner;
    private UUID shopId;
    private final Pageable pageable = PageRequest.of(0, 12);

    // Fixed clock: 2026-12-31 01:30 AM IST (which is STILL 2026-12-30 20:00:00 UTC!)
    // Deliberately tests IST vs UTC date boundary.
    private static final Instant NOW_IST_EARLY_MORNING = Instant.parse("2026-12-30T20:00:00Z");

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(NOW_IST_EARLY_MORNING, ZoneId.of("UTC"));
        receiptService = new ReceiptService(
                receiptRepository, itemRepository, paymentRepository,
                appointmentRepository, appointmentServiceItemRepository,
                shopService, ownershipValidator, notificationService,
                pdfGenerator, mailSender, fixedClock, "no-reply@smartslot.local", "INR"
        );
        shopId = UUID.randomUUID();
        owner = new UserPrincipal(UUID.randomUUID(), "owner@test.local", "hash", Role.SHOP_OWNER, false, true);

        lenient().when(shop.getId()).thenReturn(shopId);
        when(shop.getTimezone()).thenReturn("Asia/Calcutta");
        when(shopService.requireOwnedShop(owner, shopId)).thenReturn(shop);
        lenient().when(receiptRepository.findByShopAndOptionalStatus(any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<Receipt>(List.of()));
        lenient().when(receiptRepository.sumTotalBilledByShop(any(), any(), any())).thenReturn(BigDecimal.ZERO);
        lenient().when(receiptRepository.sumCollectedByShop(any(), any(), any())).thenReturn(BigDecimal.ZERO);
        lenient().when(receiptRepository.sumPendingBalanceByShop(any(), any(), any())).thenReturn(BigDecimal.ZERO);
        lenient().when(receiptRepository.countPendingBillsByShop(any(), any(), any())).thenReturn(0L);
    }

    @Test
    void todayUsesShopTimezoneBoundaryNotUtc() {
        receiptService.listOwnerReceipts(owner, shopId, null, null, "TODAY", null, null, pageable);

        ArgumentCaptor<Instant> startCap = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> endCap = ArgumentCaptor.forClass(Instant.class);
        verify(receiptRepository).findByShopAndOptionalStatus(
                eq(shopId), eq(null), startCap.capture(), endCap.capture(), eq(pageable));

        // 2026-12-31 00:00:00 IST == 2026-12-30T18:30:00Z
        // 2027-01-01 00:00:00 IST == 2026-12-31T18:30:00Z
        assertEquals(Instant.parse("2026-12-30T18:30:00Z"), startCap.getValue());
        assertEquals(Instant.parse("2026-12-31T18:30:00Z"), endCap.getValue());

        // Same exact bounds must be passed to ALL 4 KPI queries
        verify(receiptRepository).sumTotalBilledByShop(shopId, startCap.getValue(), endCap.getValue());
        verify(receiptRepository).sumCollectedByShop(shopId, startCap.getValue(), endCap.getValue());
        verify(receiptRepository).sumPendingBalanceByShop(shopId, startCap.getValue(), endCap.getValue());
        verify(receiptRepository).countPendingBillsByShop(shopId, startCap.getValue(), endCap.getValue());
    }

    @Test
    void weekStartsMondayThroughEndOfTodayInShopTimezone() {
        // 2026-12-31 is Thursday -> Monday is 2026-12-28
        receiptService.listOwnerReceipts(owner, shopId, PaymentStatus.PAID, null, "WEEK", null, null, pageable);

        ArgumentCaptor<Instant> startCap = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> endCap = ArgumentCaptor.forClass(Instant.class);
        verify(receiptRepository).findByShopAndOptionalStatus(
                eq(shopId), eq(PaymentStatus.PAID), startCap.capture(), endCap.capture(), eq(pageable));

        assertEquals(Instant.parse("2026-12-27T18:30:00Z"), startCap.getValue()); // 2026-12-28 00:00 IST
        assertEquals(Instant.parse("2026-12-31T18:30:00Z"), endCap.getValue());   // 2027-01-01 00:00 IST
    }

    @Test
    void monthStartsFirstOfMonthThroughEndOfTodayInShopTimezone() {
        receiptService.listOwnerReceipts(owner, shopId, null, null, "MONTH", null, null, pageable);

        ArgumentCaptor<Instant> startCap = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> endCap = ArgumentCaptor.forClass(Instant.class);
        verify(receiptRepository).findByShopAndOptionalStatus(
                eq(shopId), eq(null), startCap.capture(), endCap.capture(), eq(pageable));

        assertEquals(Instant.parse("2026-11-30T18:30:00Z"), startCap.getValue()); // 2026-12-01 00:00 IST
        assertEquals(Instant.parse("2026-12-31T18:30:00Z"), endCap.getValue());   // 2027-01-01 00:00 IST
    }

    @Test
    void customSingleDayRangeIsStrictlyInclusiveOfOnlyThatDayAndOverridesPreset() {
        receiptService.listOwnerReceipts(
                owner, shopId, null, null, "MONTH",
                LocalDate.of(2026, 12, 29),
                LocalDate.of(2026, 12, 29),
                pageable
        );

        ArgumentCaptor<Instant> startCap = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> endCap = ArgumentCaptor.forClass(Instant.class);
        verify(receiptRepository).findByShopAndOptionalStatus(
                eq(shopId), eq(null), startCap.capture(), endCap.capture(), eq(pageable));

        assertEquals(Instant.parse("2026-12-28T18:30:00Z"), startCap.getValue()); // 2026-12-29 00:00 IST
        assertEquals(Instant.parse("2026-12-29T18:30:00Z"), endCap.getValue());   // 2026-12-30 00:00 IST
    }

    @Test
    void customFromOnlyLeavesUpperBoundOpen() {
        receiptService.listOwnerReceipts(
                owner, shopId, null, null, null,
                LocalDate.of(2026, 12, 30),
                null,
                pageable
        );

        ArgumentCaptor<Instant> startCap = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> endCap = ArgumentCaptor.forClass(Instant.class);
        verify(receiptRepository).findByShopAndOptionalStatus(
                eq(shopId), eq(null), startCap.capture(), endCap.capture(), eq(pageable));

        assertEquals(Instant.parse("2026-12-29T18:30:00Z"), startCap.getValue());
        assertEquals(Instant.parse("2100-01-01T00:00:00Z"), endCap.getValue());
    }

    @Test
    void customReversedRangeThrowsBadRequest() {
        assertThrows(BadRequestException.class, () -> receiptService.listOwnerReceipts(
                owner, shopId, null, null, null,
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2026, 12, 29),
                pageable
        ));
    }

    @Test
    void allTimeUsesWideBoundsAndSupportsSearch() {
        when(receiptRepository.searchByShop(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<Receipt>(List.of()));

        receiptService.listOwnerReceipts(owner, shopId, null, "  W3WNQD ", null, null, null, pageable);

        verify(receiptRepository).searchByShop(
                shopId, null, Instant.EPOCH, Instant.parse("2100-01-01T00:00:00Z"), "%w3wnqd%", pageable);
    }
}
