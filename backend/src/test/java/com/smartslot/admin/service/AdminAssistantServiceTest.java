package com.smartslot.admin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartslot.admin.dto.AdminAskResponse;
import com.smartslot.admin.dto.AdminDashboardResponse;
import com.smartslot.admin.dto.AdminInsightsResponse;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.complaint.entity.ComplaintStatus;
import com.smartslot.complaint.repository.ComplaintRepository;
import com.smartslot.exception.AppException;
import com.smartslot.security.InMemoryRateLimitStore;
import com.smartslot.shop.repository.ShopRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAssistantServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-02T06:00:00Z");

    @Mock
    private ShopRepository shopRepository;
    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private ComplaintRepository complaintRepository;
    @Mock
    private AdminAiInsightsService insightsService;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private ObjectProvider<org.springframework.ai.chat.client.ChatClient.Builder> builderProvider;

    private AdminAssistantService service;
    private InMemoryRateLimitStore rateLimitStore;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        rateLimitStore = new InMemoryRateLimitStore(clock);
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new AdminAssistantService(
                shopRepository,
                appointmentRepository,
                complaintRepository,
                insightsService,
                rateLimitStore,
                builderProvider,
                new ObjectMapper(),
                clock,
                transactionManager,
                "",
                "gemini-3.5-flash-lite"
        );
    }

    @Test
    void detectsAllFourCorePromptsAndDateRanges() {
        assertEquals("TOP_SHOPS_BOOKINGS", service.detectIntent("Which shops received the most bookings this month?"));
        assertEquals("MONTH", service.detectDateWindow("Which shops received the most bookings this month?", "WEEK").key());

        assertEquals("DECLINING_RATINGS", service.detectIntent("Show shops with declining ratings."));

        assertEquals("CANCELLED_BOOKINGS", service.detectIntent("How many bookings were cancelled this week?"));
        assertEquals("WEEK", service.detectDateWindow("How many bookings were cancelled this week?", "MONTH").key());

        assertEquals("CATEGORY_REVENUE", service.detectIntent("Which service category generates the most revenue?"));
    }

    @Test
    void mostBookedShopsReturnsBarChartAndExactCounts() {
        ShopRepository.ShopBookingBreakdownProjection p1 = mock(ShopRepository.ShopBookingBreakdownProjection.class);
        UUID shopId = UUID.randomUUID();
        when(p1.getShopId()).thenReturn(shopId);
        when(p1.getShopName()).thenReturn("Naveen Hair Styles");
        when(p1.getCategoryName()).thenReturn("Salon");
        when(p1.getAvgRating()).thenReturn(new BigDecimal("4.80"));
        when(p1.getTotalBookings()).thenReturn(14L);
        when(p1.getCompletedBookings()).thenReturn(12L);
        when(p1.getCancelledBookings()).thenReturn(1L);
        when(shopRepository.findShopBookingsInRange(any(), any(), anyInt())).thenReturn(List.of(p1));

        AdminAskResponse res = service.ask(UUID.randomUUID(), "Which shops received the most bookings this month?", "WEEK");

        assertEquals("TOP_SHOPS_BOOKINGS", res.intent());
        assertEquals("MONTH", res.detectedRange());
        assertFalse(res.aiGenerated());
        assertTrue(res.answer().contains("Naveen Hair Styles"));
        assertTrue(res.answer().contains("14"));
        assertNotNull(res.chart());
        assertEquals("BAR", res.chart().type());
        assertEquals(1, res.chart().points().size());
        assertEquals("/admin/shops/" + shopId, res.chart().points().get(0).linkPath());
    }

    @Test
    void decliningRatingsReturnsComparisonChartWhenDropsExist() {
        ShopRepository.RatingTrendProjection r1 = mock(ShopRepository.RatingTrendProjection.class);
        when(r1.getShopId()).thenReturn(UUID.randomUUID());
        when(r1.getShopName()).thenReturn("Style Hub");
        when(r1.getCategoryName()).thenReturn("Salon");
        when(r1.getRecentAvg()).thenReturn(new BigDecimal("3.20"));
        when(r1.getPriorAvg()).thenReturn(new BigDecimal("4.60"));
        when(r1.getRecentCount()).thenReturn(3L);
        when(r1.getPriorCount()).thenReturn(5L);
        when(r1.getDelta()).thenReturn(new BigDecimal("-1.40"));
        when(shopRepository.findShopsWithDecliningRatings(any(), anyInt())).thenReturn(List.of(r1));

        AdminAskResponse res = service.ask(UUID.randomUUID(), "Show shops with declining ratings.", "WEEK");

        assertEquals("DECLINING_RATINGS", res.intent());
        assertEquals("COMPARISON", res.chart().type());
        assertEquals("-1.4 ★", res.chart().points().get(0).delta());
        assertTrue(res.answer().contains("Style Hub"));
    }

    @Test
    void cancelledBookingsComputesRateAndReturnsChart() {
        when(appointmentRepository.countByStartTimeGreaterThanEqualAndStartTimeLessThan(any(), any())).thenReturn(20L);
        when(appointmentRepository.countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(eq(AppointmentStatus.CANCELLED), any(), any())).thenReturn(4L);
        when(appointmentRepository.countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(eq(AppointmentStatus.COMPLETED), any(), any())).thenReturn(14L);
        when(appointmentRepository.countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(eq(AppointmentStatus.NO_SHOW), any(), any())).thenReturn(1L);
        when(shopRepository.findShopBookingsInRange(any(), any(), anyInt())).thenReturn(List.of());
        when(insightsService.buildInsights("WEEK")).thenReturn(new AdminInsightsResponse(
                "WEEK", "This Week (Last 7 Days)",
                LocalDate.of(2026, 12, 27), LocalDate.of(2027, 1, 2),
                new AdminDashboardResponse(10, 8, 2, 5, 1, 4, 0, 20, 1, 14, 4, 3, 0),
                2, 1, 1, 20, 1, 14, 4, 1, 0, 1, 2, 1, 20, 77.8, 20.0, 85,
                List.of(), List.of(), List.of(), List.of(), List.of(), NOW
        ));

        AdminAskResponse res = service.ask(UUID.randomUUID(), "How many bookings were cancelled this week?", "MONTH");

        assertEquals("CANCELLED_BOOKINGS", res.intent());
        assertEquals("WEEK", res.detectedRange());
        assertTrue(res.answer().contains("4 booking(s)"));
        assertTrue(res.answer().contains("20.0%"));
        assertEquals("STACKED_BAR", res.chart().type());
    }

    @Test
    void categoryRevenueRanksByBilledAmount() {
        ShopRepository.CategoryRevenueProjection c1 = mock(ShopRepository.CategoryRevenueProjection.class);
        when(c1.getCategoryName()).thenReturn("Salon");
        when(c1.getShopCount()).thenReturn(4L);
        when(c1.getReceiptCount()).thenReturn(5L);
        when(c1.getTotalBilled()).thenReturn(new BigDecimal("1850.00"));
        when(c1.getTotalCollected()).thenReturn(new BigDecimal("1600.00"));
        when(shopRepository.findCategoryRevenueInRange(any(), any(), anyInt())).thenReturn(List.of(c1));

        AdminAskResponse res = service.ask(UUID.randomUUID(), "Which service category generates the most revenue?", "MONTH");

        assertEquals("CATEGORY_REVENUE", res.intent());
        assertEquals("₹", res.chart().valuePrefix());
        assertEquals(1850.0, res.chart().points().get(0).value());
        assertTrue(res.answer().contains("Salon"));
    }

    @Test
    void enforcesDailyQuotaPerAdmin() {
        UUID adminId = UUID.randomUUID();
        when(shopRepository.findCategoryRevenueInRange(any(), any(), anyInt())).thenReturn(List.of());
        for (int i = 0; i < 150; i++) {
            service.ask(adminId, "Which service category generates the most revenue?", "MONTH");
        }
        assertThrows(AppException.class,
                () -> service.ask(adminId, "Which service category generates the most revenue?", "MONTH"));
    }
}
