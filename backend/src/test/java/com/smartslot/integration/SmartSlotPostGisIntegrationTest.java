package com.smartslot.integration;

import com.smartslot.appointment.dto.AppointmentResponse;
import com.smartslot.appointment.dto.BookAppointmentRequest;
import com.smartslot.appointment.dto.UpdateAppointmentStatusRequest;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.service.AppointmentService;
import com.smartslot.availability.entity.EmployeeWorkingHours;
import com.smartslot.availability.entity.ShopWorkingHours;
import com.smartslot.availability.repository.EmployeeWorkingHoursRepository;
import com.smartslot.availability.repository.ShopWorkingHoursRepository;
import com.smartslot.category.entity.Category;
import com.smartslot.category.repository.CategoryRepository;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.employee.entity.Employee;
import com.smartslot.employee.entity.EmployeeServiceMapping;
import com.smartslot.employee.repository.EmployeeRepository;
import com.smartslot.employee.repository.EmployeeServiceMappingRepository;
import com.smartslot.exception.ConflictException;
import com.smartslot.review.dto.CreateReviewRequest;
import com.smartslot.review.service.ReviewService;
import com.smartslot.security.UserPrincipal;
import com.smartslot.service.entity.ShopServiceEntity;
import com.smartslot.service.repository.ShopServiceRepository;
import com.smartslot.shop.dto.ShopSummaryResponse;
import com.smartslot.shop.entity.ApprovalStatus;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.repository.ShopRepository;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live PostgreSQL 16 + PostGIS 3.4 integration test verifying:
 * 1. Flyway V1–V7 migrations & Hibernate ddl-auto=validate pass cleanly.
 * 2. PostGIS ST_DWithin / ST_Distance 1 km nearby discovery & approval visibility rules.
 * 3. 10-thread concurrent double-booking prevention (row lock + GiST exclusion constraint).
 * 4. Raw DB-level exclusion constraint (SQLState 23P01) and back-to-back half-open slot '[)'.
 * 5. Review rating aggregation trigger updating shops.avg_rating & review_count.
 *
 * Run with: RUN_PG_IT=true mvn test -Dtest=SmartSlotPostGisIntegrationTest
 */
@SpringBootTest
@ActiveProfiles("dev")
@EnabledIfEnvironmentVariable(named = "RUN_PG_IT", matches = "true")
class SmartSlotPostGisIntegrationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ShopRepository shopRepository;
    @Autowired private ShopServiceRepository shopServiceRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private EmployeeServiceMappingRepository mappingRepository;
    @Autowired private ShopWorkingHoursRepository shopHoursRepository;
    @Autowired private EmployeeWorkingHoursRepository empHoursRepository;
    @Autowired private ShopService shopService;
    @Autowired private AppointmentService appointmentService;
    @Autowired private ReviewService reviewService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void verifiesPostGisNearbyDiscoveryConcurrencyConstraintAndRatingTrigger() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        User owner = userRepository.save(new User("it-owner-" + tag + "@smartslot.local", "hash", "IT Owner", null, Role.SHOP_OWNER));
        User customer = userRepository.save(new User("it-cust-" + tag + "@smartslot.local", "hash", "IT Customer", null, Role.CUSTOMER));
        try {
            runPostGisChecks(tag, owner, customer);
        } finally {
            cleanupTestData(owner.getId(), customer.getId());
        }
    }

    private void runPostGisChecks(String tag, User owner, User customer) throws Exception {
        Category cat = categoryRepository.findBySlug("salon-barber").orElseThrow();

        // Unique remote anchor coordinate so other test runs never collide
        double baseLat = 10.0000;
        double baseLng = 76.0000;

        // Shop A: ~0.33 km north (APPROVED)
        Shop shopA = createShop(owner, cat, "IT Shop A " + tag, baseLat + 0.003, baseLng, ApprovalStatus.APPROVED);
        // Shop B: ~0.78 km north (APPROVED)
        Shop shopB = createShop(owner, cat, "IT Shop B " + tag, baseLat + 0.007, baseLng, ApprovalStatus.APPROVED);
        // Shop C: ~2.22 km north (APPROVED, outside 1 km)
        Shop shopC = createShop(owner, cat, "IT Shop C " + tag, baseLat + 0.020, baseLng, ApprovalStatus.APPROVED);
        // Shop D: ~0.22 km north (PENDING — must be hidden!)
        Shop shopD = createShop(owner, cat, "IT Shop D " + tag, baseLat + 0.002, baseLng, ApprovalStatus.PENDING);

        // --- 1. PostGIS 1 km radius discovery ---
        PageResponse<ShopSummaryResponse> nearby = shopService.findNearbyShops(
                baseLat, baseLng, 1000.0, null, null, null, tag, 0, 20
        );
        List<UUID> returnedIds = nearby.content().stream().map(ShopSummaryResponse::id).toList();
        assertEquals(List.of(shopA.getId(), shopB.getId()), returnedIds,
                "Only approved shops within 1 km must be returned, sorted ascending by distance");
        assertTrue(nearby.content().get(0).distanceMeters() < nearby.content().get(1).distanceMeters());
        assertTrue(returnedIds.stream().noneMatch(id -> id.equals(shopC.getId()) || id.equals(shopD.getId())));

        // --- 1b. Any-distance discovery returns approved shops outside radius, still sorted nearest-first ---
        PageResponse<ShopSummaryResponse> allByDistance = shopService.findNearbyShops(
                baseLat, baseLng, 1000.0, true, null, null, null, tag, 0, 20
        );
        List<UUID> allIds = allByDistance.content().stream().map(ShopSummaryResponse::id).toList();
        assertEquals(List.of(shopA.getId(), shopB.getId(), shopC.getId()), allIds,
                "Any-distance search must include approved out-of-range shops sorted by distance and exclude pending ones");
        assertTrue(allByDistance.content().get(2).distanceMeters() > 1000);

        // --- 2. Setup service, employee, and 7-day working hours ---
        ShopServiceEntity haircut = shopServiceRepository.save(
                new ShopServiceEntity(shopA, "Haircut " + tag, null, new BigDecimal("150.00"), 30));
        Employee emp = employeeRepository.save(new Employee(shopA, "Rohan " + tag, "Stylist", null, null));
        mappingRepository.save(new EmployeeServiceMapping(emp, haircut, shopA, true));
        for (short dow = 1; dow <= 7; dow++) {
            shopHoursRepository.save(new ShopWorkingHours(shopA, dow, LocalTime.of(9, 0), LocalTime.of(21, 0), false));
            empHoursRepository.save(new EmployeeWorkingHours(emp, dow, LocalTime.of(9, 0), LocalTime.of(21, 0), true));
        }

        // --- 3. 10-thread concurrent double-booking race ---
        Instant slotStart = LocalDate.now(ZoneOffset.UTC).plusDays(2).atTime(10, 0).toInstant(ZoneOffset.UTC);
        UserPrincipal custPrincipal = UserPrincipal.from(customer);

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<AppointmentResponse> won = new ArrayList<>();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    startGate.await();
                    AppointmentResponse r = appointmentService.bookOnline(
                            custPrincipal,
                            new BookAppointmentRequest(shopA.getId(), haircut.getId(), emp.getId(), slotStart, "race")
                    );
                    successes.incrementAndGet();
                    synchronized (won) { won.add(r); }
                } catch (ConflictException ex) {
                    conflicts.incrementAndGet();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        ready.await();
        startGate.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        assertEquals(1, successes.get(), "Exactly 1 concurrent booking must win");
        assertEquals(9, conflicts.get(), "All other 9 concurrent bookings must receive ConflictException");

        Integer confirmedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM appointments WHERE employee_id = ? AND start_time = ? AND status = 'CONFIRMED'",
                Integer.class, emp.getId(), Timestamp.from(slotStart)
        );
        assertEquals(1, confirmedCount);

        // --- 4. Direct DB-level GiST exclusion constraint (SQLState 23P01) ---
        DataIntegrityViolationException ex = assertThrows(DataIntegrityViolationException.class, () ->
                jdbcTemplate.update("""
                        INSERT INTO appointments
                        (booking_reference, shop_id, service_id, employee_id, customer_id,
                         booking_source, start_time, end_time, duration_minutes_snapshot, price_snapshot, status)
                        VALUES (?, ?, ?, ?, ?, 'ONLINE', ?, ?, 30, 150.00, 'CONFIRMED')
                        """,
                        "SS-RAW-" + tag, shopA.getId(), haircut.getId(), emp.getId(), customer.getId(),
                        Timestamp.from(slotStart.plusSeconds(600)), Timestamp.from(slotStart.plusSeconds(2400))
                )
        );
        assertEquals("23P01", findSqlState(ex), "GiST exclusion constraint must raise SQLState 23P01");

        // --- 5. Back-to-back half-open '[)' booking [10:30, 11:00) succeeds ---
        Instant nextSlotStart = slotStart.plusSeconds(1800);
        AppointmentResponse backToBack = appointmentService.bookOnline(
                custPrincipal,
                new BookAppointmentRequest(shopA.getId(), haircut.getId(), emp.getId(), nextSlotStart, "back-to-back")
        );
        assertEquals(AppointmentStatus.CONFIRMED, backToBack.status());

        // --- 6. Review aggregation trigger ---
        UUID wonId = won.get(0).id();
        jdbcTemplate.update("UPDATE appointments SET start_time = ?, end_time = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(3600)),
                Timestamp.from(Instant.now().minusSeconds(1800)),
                wonId);
        appointmentService.updateStatusByOwnerOrAdmin(
                UserPrincipal.from(owner), wonId, new UpdateAppointmentStatusRequest(AppointmentStatus.COMPLETED, "Done"));
        reviewService.createReview(custPrincipal, new CreateReviewRequest(wonId, 5, "Excellent zero-wait haircut!"));

        Shop reloaded = shopRepository.findById(shopA.getId()).orElseThrow();
        assertEquals(new BigDecimal("5.00"), reloaded.getAvgRating());
        assertEquals(1, reloaded.getReviewCount());

        // --- 7. Regression: nullable filters on PostgreSQL (owner/admin/customer listing) ---
        var ownerPage = appointmentService.listOwnerAppointments(
                owner.getId(), shopA.getId(), null, null, null, null, null, PageRequest.of(0, 12));
        assertEquals(2, ownerPage.totalElements());
        var adminPage = appointmentService.listAdminAppointments(
                shopA.getId(), null, null, null, null, PageRequest.of(0, 12));
        assertEquals(2, adminPage.totalElements());
        var custPage = appointmentService.listCustomerAppointments(
                customer.getId(), null, PageRequest.of(0, 12));
        assertEquals(2, custPage.totalElements());
    }

    private void cleanupTestData(UUID ownerId, UUID customerId) {
        List<UUID> userIds = List.of(ownerId, customerId);
        List<UUID> shopIds = jdbcTemplate.queryForList(
                "SELECT id FROM shops WHERE owner_id = ?", UUID.class, ownerId);
        for (UUID uid : userIds) {
            jdbcTemplate.update("DELETE FROM notifications WHERE user_id = ?", uid);
        }
        if (!shopIds.isEmpty()) {
            for (UUID shopId : shopIds) {
                List<UUID> apptIds = jdbcTemplate.queryForList(
                        "SELECT id FROM appointments WHERE shop_id = ?", UUID.class, shopId);
                for (UUID apptId : apptIds) {
                    jdbcTemplate.update("DELETE FROM appointment_reminders WHERE appointment_id = ?", apptId);
                    jdbcTemplate.update("DELETE FROM appointment_services WHERE appointment_id = ?", apptId);
                    jdbcTemplate.update("DELETE FROM appointment_status_history WHERE appointment_id = ?", apptId);
                    jdbcTemplate.update("DELETE FROM reviews WHERE appointment_id = ?", apptId);
                }
                jdbcTemplate.update("DELETE FROM reviews WHERE shop_id = ?", shopId);
                jdbcTemplate.update("DELETE FROM appointments WHERE shop_id = ?", shopId);
                jdbcTemplate.update("DELETE FROM employee_services WHERE shop_id = ?", shopId);
                jdbcTemplate.update(
                        "DELETE FROM employee_working_hours WHERE employee_id IN (SELECT id FROM employees WHERE shop_id = ?)",
                        shopId);
                jdbcTemplate.update("DELETE FROM shop_working_hours WHERE shop_id = ?", shopId);
                jdbcTemplate.update("DELETE FROM employees WHERE shop_id = ?", shopId);
                jdbcTemplate.update("DELETE FROM shop_services WHERE shop_id = ?", shopId);
                jdbcTemplate.update("DELETE FROM shops WHERE id = ?", shopId);
            }
        }
        for (UUID uid : userIds) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", uid);
        }
    }

    private Shop createShop(User owner, Category cat, String name, double lat, double lng, ApprovalStatus status) {
        Shop s = new Shop(owner, cat, name, "1 Main Rd", "Area", "Bengaluru", "KA", "560038",
                BigDecimal.valueOf(lat), BigDecimal.valueOf(lng));
        s.setTimezone("UTC");
        s.setApprovalStatus(status);
        s.setActive(true);
        return shopRepository.save(s);
    }

    private String findSqlState(Throwable t) {
        Throwable c = t;
        while (c != null) {
            if (c instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
            c = c.getCause();
        }
        return null;
    }
}
