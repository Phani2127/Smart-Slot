package com.smartslot.availability.service;

import com.smartslot.availability.dto.TimeSlotResponse;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure, deterministic, DST- and timezone-safe slot generator.
 * Converts local shop/employee schedule windows and recurring breaks into UTC {@link Instant}
 * intervals via {@link ZoneId}, intersects shop and employee windows, and subtracts breaks,
 * holidays, one-off blocked times, and confirmed appointments using half-open {@code [start, end)}
 * semantics so back-to-back bookings are permitted.
 */
@Service
public class SlotGeneratorService {

    private static final DateTimeFormatter LOCAL_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    public record TimeInterval(Instant start, Instant end) {
        public boolean overlaps(TimeInterval other) {
            return this.start.isBefore(other.end) && this.end.isAfter(other.start);
        }
    }

    public record LocalTimeWindow(LocalTime start, LocalTime end) {
    }

    public record SlotGenerationInput(
            LocalDate date,
            ZoneId zoneId,
            Instant now,
            int serviceDurationMinutes,
            int slotIntervalMinutes,
            int minBookingLeadMinutes,
            int maxAdvanceBookingDays,
            boolean shopClosed,
            boolean shopHoliday,
            LocalTimeWindow shopWindow,
            List<LocalTimeWindow> shopBreaks,
            List<UUID> candidateEmployeeIds,
            Map<UUID, Boolean> employeeNotWorkingMap,
            Map<UUID, LocalTimeWindow> employeeWindows,
            Map<UUID, List<LocalTimeWindow>> employeeBreaks,
            Set<UUID> employeeHolidays,
            List<TimeInterval> shopBlockedTimes,
            Map<UUID, List<TimeInterval>> employeeBlockedTimes,
            Map<UUID, List<TimeInterval>> employeeAppointments
    ) {
    }

    public List<TimeSlotResponse> generateSlots(SlotGenerationInput input) {
        if (input.shopClosed() || input.shopHoliday() || input.shopWindow() == null
                || input.candidateEmployeeIds().isEmpty()
                || input.serviceDurationMinutes() <= 0
                || input.slotIntervalMinutes() <= 0) {
            return List.of();
        }

        LocalDate todayInShopZone = input.now().atZone(input.zoneId()).toLocalDate();
        LocalDate maxAllowedDate = todayInShopZone.plusDays(input.maxAdvanceBookingDays());
        if (input.date().isBefore(todayInShopZone) || input.date().isAfter(maxAllowedDate)) {
            return List.of();
        }

        Instant earliestAllowedStart = input.now().plus(Duration.ofMinutes(input.minBookingLeadMinutes()));
        Duration serviceDuration = Duration.ofMinutes(input.serviceDurationMinutes());
        Duration step = Duration.ofMinutes(input.slotIntervalMinutes());

        Instant shopStart = toUtcInstant(input.date(), input.shopWindow().start(), input.zoneId());
        Instant shopEnd = toUtcInstant(input.date(), input.shopWindow().end(), input.zoneId());
        if (!shopEnd.isAfter(shopStart)) {
            return List.of();
        }

        List<TimeInterval> shopBusy = new ArrayList<>();
        if (input.shopBreaks() != null) {
            for (LocalTimeWindow brk : input.shopBreaks()) {
                addIfValid(shopBusy,
                        toUtcInstant(input.date(), brk.start(), input.zoneId()),
                        toUtcInstant(input.date(), brk.end(), input.zoneId()));
            }
        }
        if (input.shopBlockedTimes() != null) {
            shopBusy.addAll(input.shopBlockedTimes());
        }

        // Precompute effective window and combined busy intervals per eligible employee
        record EmployeeSchedule(UUID employeeId, TimeInterval window, List<TimeInterval> busy) {}
        List<EmployeeSchedule> schedules = new ArrayList<>();

        for (UUID empId : input.candidateEmployeeIds()) {
            if (input.employeeHolidays() != null && input.employeeHolidays().contains(empId)) {
                continue;
            }
            if (Boolean.TRUE.equals(input.employeeNotWorkingMap() != null
                    ? input.employeeNotWorkingMap().get(empId) : Boolean.FALSE)) {
                continue;
            }

            Instant winStart = shopStart;
            Instant winEnd = shopEnd;
            LocalTimeWindow empWindow = input.employeeWindows() != null ? input.employeeWindows().get(empId) : null;
            if (empWindow != null) {
                Instant empStart = toUtcInstant(input.date(), empWindow.start(), input.zoneId());
                Instant empEnd = toUtcInstant(input.date(), empWindow.end(), input.zoneId());
                winStart = max(shopStart, empStart);
                winEnd = min(shopEnd, empEnd);
            }
            if (!winEnd.isAfter(winStart)) {
                continue;
            }

            List<TimeInterval> empBusy = new ArrayList<>(shopBusy);
            List<LocalTimeWindow> empBrks = input.employeeBreaks() != null
                    ? input.employeeBreaks().getOrDefault(empId, List.of()) : List.of();
            for (LocalTimeWindow brk : empBrks) {
                addIfValid(empBusy,
                        toUtcInstant(input.date(), brk.start(), input.zoneId()),
                        toUtcInstant(input.date(), brk.end(), input.zoneId()));
            }
            if (input.employeeBlockedTimes() != null) {
                empBusy.addAll(input.employeeBlockedTimes().getOrDefault(empId, List.of()));
            }
            if (input.employeeAppointments() != null) {
                empBusy.addAll(input.employeeAppointments().getOrDefault(empId, List.of()));
            }
            schedules.add(new EmployeeSchedule(empId, new TimeInterval(winStart, winEnd), empBusy));
        }

        if (schedules.isEmpty()) {
            return List.of();
        }

        List<TimeSlotResponse> result = new ArrayList<>();
        for (Instant cursor = shopStart; !cursor.plus(serviceDuration).isAfter(shopEnd); cursor = cursor.plus(step)) {
            if (cursor.isBefore(earliestAllowedStart)) {
                continue;
            }
            Instant slotEnd = cursor.plus(serviceDuration);
            TimeInterval candidate = new TimeInterval(cursor, slotEnd);

            List<UUID> freeEmployees = new ArrayList<>();
            for (EmployeeSchedule schedule : schedules) {
                if (!candidate.start().isBefore(schedule.window().start())
                        && !candidate.end().isAfter(schedule.window().end())
                        && !overlapsAny(candidate, schedule.busy())) {
                    freeEmployees.add(schedule.employeeId());
                }
            }

            if (!freeEmployees.isEmpty()) {
                ZonedDateTime localStart = cursor.atZone(input.zoneId());
                ZonedDateTime localEnd = slotEnd.atZone(input.zoneId());
                result.add(new TimeSlotResponse(
                        cursor,
                        slotEnd,
                        localStart.toLocalTime().format(LOCAL_TIME_FMT),
                        localEnd.toLocalTime().format(LOCAL_TIME_FMT),
                        freeEmployees.size(),
                        Collections.unmodifiableList(freeEmployees)
                ));
            }
        }
        return result;
    }

    /**
     * Strict validation of a single requested {@code [startTime, endTime)} interval for a specific employee.
     * Reuses the same timezone, break, holiday, block, and working-window rules as slot generation.
     */
    public boolean isEmployeeIntervalAvailable(
            Instant startTime,
            Instant endTime,
            ZoneId zoneId,
            boolean shopClosed,
            boolean shopHoliday,
            LocalTimeWindow shopWindow,
            List<LocalTimeWindow> shopBreaks,
            boolean employeeHoliday,
            boolean employeeExplicitlyNotWorking,
            LocalTimeWindow employeeWindow,
            List<LocalTimeWindow> employeeBreaks,
            List<TimeInterval> blockedTimes,
            List<TimeInterval> confirmedAppointments
    ) {
        if (shopClosed || shopHoliday || employeeHoliday || employeeExplicitlyNotWorking || shopWindow == null) {
            return false;
        }
        if (!endTime.isAfter(startTime)) {
            return false;
        }

        LocalDate startDate = startTime.atZone(zoneId).toLocalDate();
        LocalDate endDate = endTime.minusNanos(1).atZone(zoneId).toLocalDate();
        if (!startDate.equals(endDate)) {
            return false;
        }

        Instant shopStart = toUtcInstant(startDate, shopWindow.start(), zoneId);
        Instant shopEnd = toUtcInstant(startDate, shopWindow.end(), zoneId);
        Instant winStart = shopStart;
        Instant winEnd = shopEnd;

        if (employeeWindow != null) {
            winStart = max(shopStart, toUtcInstant(startDate, employeeWindow.start(), zoneId));
            winEnd = min(shopEnd, toUtcInstant(startDate, employeeWindow.end(), zoneId));
        }

        if (startTime.isBefore(winStart) || endTime.isAfter(winEnd)) {
            return false;
        }

        TimeInterval candidate = new TimeInterval(startTime, endTime);

        if (shopBreaks != null) {
            for (LocalTimeWindow brk : shopBreaks) {
                TimeInterval brkInterval = new TimeInterval(
                        toUtcInstant(startDate, brk.start(), zoneId),
                        toUtcInstant(startDate, brk.end(), zoneId)
                );
                if (brkInterval.end().isAfter(brkInterval.start()) && candidate.overlaps(brkInterval)) {
                    return false;
                }
            }
        }
        if (employeeBreaks != null) {
            for (LocalTimeWindow brk : employeeBreaks) {
                TimeInterval brkInterval = new TimeInterval(
                        toUtcInstant(startDate, brk.start(), zoneId),
                        toUtcInstant(startDate, brk.end(), zoneId)
                );
                if (brkInterval.end().isAfter(brkInterval.start()) && candidate.overlaps(brkInterval)) {
                    return false;
                }
            }
        }
        if (blockedTimes != null && overlapsAny(candidate, blockedTimes)) {
            return false;
        }
        return confirmedAppointments == null || !overlapsAny(candidate, confirmedAppointments);
    }

    public static Instant toUtcInstant(LocalDate date, LocalTime time, ZoneId zoneId) {
        return ZonedDateTime.of(date, time, zoneId).toInstant();
    }

    private boolean overlapsAny(TimeInterval candidate, List<TimeInterval> intervals) {
        for (TimeInterval busy : intervals) {
            if (candidate.overlaps(busy)) {
                return true;
            }
        }
        return false;
    }

    private void addIfValid(List<TimeInterval> list, Instant start, Instant end) {
        if (end.isAfter(start)) {
            list.add(new TimeInterval(start, end));
        }
    }

    private Instant max(Instant a, Instant b) {
        return a.isAfter(b) ? a : b;
    }

    private Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }
}
