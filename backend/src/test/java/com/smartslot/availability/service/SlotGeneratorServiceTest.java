package com.smartslot.availability.service;

import com.smartslot.availability.dto.TimeSlotResponse;
import com.smartslot.availability.service.SlotGeneratorService.LocalTimeWindow;
import com.smartslot.availability.service.SlotGeneratorService.SlotGenerationInput;
import com.smartslot.availability.service.SlotGeneratorService.TimeInterval;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotGeneratorServiceTest {

    private final SlotGeneratorService service = new SlotGeneratorService();

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    private static final LocalDate DATE = LocalDate.of(2026, 12, 24);
    private static final Instant EARLY_MORNING = ZonedDateTime.of(DATE, LocalTime.of(6, 0), KOLKATA).toInstant();

    @Test
    void intersectsShopAndEmployeeWindowsAndRespectsInterval() {
        UUID empId = UUID.randomUUID();
        SlotGenerationInput input = new SlotGenerationInput(
                DATE, KOLKATA, EARLY_MORNING,
                30, 30, 15, 30,
                false, false,
                new LocalTimeWindow(LocalTime.of(9, 0), LocalTime.of(13, 0)),
                List.of(),
                List.of(empId),
                Map.of(),
                Map.of(empId, new LocalTimeWindow(LocalTime.of(10, 0), LocalTime.of(12, 0))),
                Map.of(),
                Set.of(),
                List.of(),
                Map.of(),
                Map.of()
        );

        List<TimeSlotResponse> slots = service.generateSlots(input);
        assertEquals(List.of("10:00", "10:30", "11:00", "11:30"),
                slots.stream().map(TimeSlotResponse::localStartTime).toList());
        assertTrue(slots.stream().allMatch(s -> s.availableEmployeeCount() == 1 && s.availableEmployeeIds().contains(empId)));
    }

    @Test
    void subtractsShopAndEmployeeBreaks() {
        UUID empId = UUID.randomUUID();
        SlotGenerationInput input = new SlotGenerationInput(
                DATE, KOLKATA, EARLY_MORNING,
                30, 30, 0, 30,
                false, false,
                new LocalTimeWindow(LocalTime.of(9, 0), LocalTime.of(12, 0)),
                List.of(new LocalTimeWindow(LocalTime.of(10, 0), LocalTime.of(10, 30))),
                List.of(empId),
                Map.of(),
                Map.of(),
                Map.of(empId, List.of(new LocalTimeWindow(LocalTime.of(11, 0), LocalTime.of(11, 30)))),
                Set.of(),
                List.of(),
                Map.of(),
                Map.of()
        );

        List<TimeSlotResponse> slots = service.generateSlots(input);
        assertEquals(List.of("09:00", "09:30", "10:30", "11:30"),
                slots.stream().map(TimeSlotResponse::localStartTime).toList());
    }

    @Test
    void returnsEmptyForShopClosedShopHolidayAndEmployeeHoliday() {
        UUID empId = UUID.randomUUID();
        SlotGenerationInput closed = baseInput(empId, true, false, Set.of());
        SlotGenerationInput shopHol = baseInput(empId, false, true, Set.of());
        SlotGenerationInput empHol = baseInput(empId, false, false, Set.of(empId));

        assertTrue(service.generateSlots(closed).isEmpty());
        assertTrue(service.generateSlots(shopHol).isEmpty());
        assertTrue(service.generateSlots(empHol).isEmpty());
    }

    @Test
    void subtractsBlockedTimesAndAllowsBackToBackAppointments() {
        UUID empId = UUID.randomUUID();
        TimeInterval appt = new TimeInterval(
                SlotGeneratorService.toUtcInstant(DATE, LocalTime.of(9, 30), KOLKATA),
                SlotGeneratorService.toUtcInstant(DATE, LocalTime.of(10, 0), KOLKATA)
        );
        TimeInterval block = new TimeInterval(
                SlotGeneratorService.toUtcInstant(DATE, LocalTime.of(10, 30), KOLKATA),
                SlotGeneratorService.toUtcInstant(DATE, LocalTime.of(11, 0), KOLKATA)
        );

        SlotGenerationInput input = new SlotGenerationInput(
                DATE, KOLKATA, EARLY_MORNING,
                30, 30, 0, 30,
                false, false,
                new LocalTimeWindow(LocalTime.of(9, 0), LocalTime.of(11, 30)),
                List.of(),
                List.of(empId),
                Map.of(),
                Map.of(),
                Map.of(),
                Set.of(),
                List.of(block),
                Map.of(),
                Map.of(empId, List.of(appt))
        );

        List<TimeSlotResponse> slots = service.generateSlots(input);
        // 09:00-09:30 and 10:00-10:30 are back-to-back with 09:30-10:00 -> allowed!
        assertEquals(List.of("09:00", "10:00", "11:00"),
                slots.stream().map(TimeSlotResponse::localStartTime).toList());
    }

    @Test
    void enforcesMinBookingLeadTimeAndMaxAdvanceDays() {
        UUID empId = UUID.randomUUID();
        Instant now = ZonedDateTime.of(DATE, LocalTime.of(9, 10), KOLKATA).toInstant();

        SlotGenerationInput leadInput = new SlotGenerationInput(
                DATE, KOLKATA, now,
                30, 30, 30, 30,
                false, false,
                new LocalTimeWindow(LocalTime.of(9, 0), LocalTime.of(11, 0)),
                List.of(),
                List.of(empId),
                Map.of(),
                Map.of(),
                Map.of(),
                Set.of(),
                List.of(),
                Map.of(),
                Map.of()
        );
        // Earliest allowed is 09:40 -> 09:00 and 09:30 excluded
        assertEquals(List.of("10:00", "10:30"),
                service.generateSlots(leadInput).stream().map(TimeSlotResponse::localStartTime).toList());

        SlotGenerationInput tooFar = new SlotGenerationInput(
                DATE.plusDays(31), KOLKATA, now,
                30, 30, 0, 30,
                false, false,
                new LocalTimeWindow(LocalTime.of(9, 0), LocalTime.of(11, 0)),
                List.of(),
                List.of(empId),
                Map.of(),
                Map.of(),
                Map.of(),
                Set.of(),
                List.of(),
                Map.of(),
                Map.of()
        );
        assertTrue(service.generateSlots(tooFar).isEmpty());
    }

    @Test
    void supportsAnyAvailableEmployeePooling() {
        UUID empA = UUID.randomUUID();
        UUID empB = UUID.randomUUID();
        TimeInterval empABusy = new TimeInterval(
                SlotGeneratorService.toUtcInstant(DATE, LocalTime.of(9, 0), KOLKATA),
                SlotGeneratorService.toUtcInstant(DATE, LocalTime.of(9, 30), KOLKATA)
        );
        SlotGenerationInput input = new SlotGenerationInput(
                DATE, KOLKATA, EARLY_MORNING,
                30, 30, 0, 30,
                false, false,
                new LocalTimeWindow(LocalTime.of(9, 0), LocalTime.of(10, 0)),
                List.of(),
                List.of(empA, empB),
                Map.of(),
                Map.of(),
                Map.of(),
                Set.of(),
                List.of(),
                Map.of(),
                Map.of(empA, List.of(empABusy))
        );

        List<TimeSlotResponse> slots = service.generateSlots(input);
        assertEquals(2, slots.size());
        assertEquals(List.of(empB), slots.get(0).availableEmployeeIds());
        assertEquals(2, slots.get(1).availableEmployeeCount());
    }

    @Test
    void handlesDstSpringForwardSafely() {
        ZoneId ny = ZoneId.of("America/New_York");
        LocalDate dstDay = LocalDate.of(2026, 3, 8);
        Instant now = ZonedDateTime.of(dstDay, LocalTime.of(0, 0), ny).toInstant();
        UUID empId = UUID.randomUUID();

        // Clocks jump from 02:00 EST to 03:00 EDT; 01:00 -> 04:00 is only 2 real elapsed hours
        SlotGenerationInput input = new SlotGenerationInput(
                dstDay, ny, now,
                30, 30, 0, 30,
                false, false,
                new LocalTimeWindow(LocalTime.of(1, 0), LocalTime.of(4, 0)),
                List.of(),
                List.of(empId),
                Map.of(),
                Map.of(),
                Map.of(),
                Set.of(),
                List.of(),
                Map.of(),
                Map.of()
        );

        List<TimeSlotResponse> slots = service.generateSlots(input);
        assertEquals(List.of("01:00", "01:30", "03:00", "03:30"),
                slots.stream().map(TimeSlotResponse::localStartTime).toList());
        assertFalse(slots.isEmpty());
    }

    private SlotGenerationInput baseInput(UUID empId, boolean closed, boolean shopHoliday, Set<UUID> empHolidays) {
        return new SlotGenerationInput(
                DATE, KOLKATA, EARLY_MORNING,
                30, 30, 0, 30,
                closed, shopHoliday,
                new LocalTimeWindow(LocalTime.of(9, 0), LocalTime.of(11, 0)),
                List.of(),
                List.of(empId),
                Map.of(),
                Map.of(),
                Map.of(),
                empHolidays,
                List.of(),
                Map.of(),
                Map.of()
        );
    }
}
