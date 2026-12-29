package com.smartslot.availability.service;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.repository.AppointmentRepository;
import com.smartslot.availability.dto.AvailabilityResponse;
import com.smartslot.availability.dto.BlockedTimeRequest;
import com.smartslot.availability.dto.BlockedTimeResponse;
import com.smartslot.availability.dto.BreakRequest;
import com.smartslot.availability.dto.BreakResponse;
import com.smartslot.availability.dto.EmployeeWorkingHoursEntryRequest;
import com.smartslot.availability.dto.EmployeeWorkingHoursResponse;
import com.smartslot.availability.dto.HolidayRequest;
import com.smartslot.availability.dto.HolidayResponse;
import com.smartslot.availability.dto.ShopWorkingHoursResponse;
import com.smartslot.availability.dto.TimeSlotResponse;
import com.smartslot.availability.dto.WorkingHoursEntryRequest;
import com.smartslot.availability.entity.BlockedTime;
import com.smartslot.availability.entity.EmployeeBreak;
import com.smartslot.availability.entity.EmployeeHoliday;
import com.smartslot.availability.entity.EmployeeWorkingHours;
import com.smartslot.availability.entity.ShopBreak;
import com.smartslot.availability.entity.ShopHoliday;
import com.smartslot.availability.entity.ShopWorkingHours;
import com.smartslot.availability.repository.BlockedTimeRepository;
import com.smartslot.availability.repository.EmployeeBreakRepository;
import com.smartslot.availability.repository.EmployeeHolidayRepository;
import com.smartslot.availability.repository.EmployeeWorkingHoursRepository;
import com.smartslot.availability.repository.ShopBreakRepository;
import com.smartslot.availability.repository.ShopHolidayRepository;
import com.smartslot.availability.repository.ShopWorkingHoursRepository;
import com.smartslot.employee.entity.Employee;
import com.smartslot.employee.repository.EmployeeRepository;
import com.smartslot.employee.repository.EmployeeServiceMappingRepository;
import com.smartslot.employee.service.EmployeeService;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ConflictException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.security.UserPrincipal;
import com.smartslot.service.entity.ShopServiceEntity;
import com.smartslot.service.service.ShopServiceManager;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.entity.User;
import com.smartslot.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class AvailabilityConfigService {

    private final ShopWorkingHoursRepository shopWorkingHoursRepository;
    private final ShopBreakRepository shopBreakRepository;
    private final EmployeeWorkingHoursRepository employeeWorkingHoursRepository;
    private final EmployeeBreakRepository employeeBreakRepository;
    private final ShopHolidayRepository shopHolidayRepository;
    private final EmployeeHolidayRepository employeeHolidayRepository;
    private final BlockedTimeRepository blockedTimeRepository;
    private final AppointmentRepository appointmentRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeServiceMappingRepository mappingRepository;
    private final ShopService shopService;
    private final ShopServiceManager shopServiceManager;
    private final EmployeeService employeeService;
    private final UserService userService;
    private final SlotGeneratorService slotGeneratorService;
    private final Clock clock;

    public AvailabilityConfigService(ShopWorkingHoursRepository shopWorkingHoursRepository,
                                     ShopBreakRepository shopBreakRepository,
                                     EmployeeWorkingHoursRepository employeeWorkingHoursRepository,
                                     EmployeeBreakRepository employeeBreakRepository,
                                     ShopHolidayRepository shopHolidayRepository,
                                     EmployeeHolidayRepository employeeHolidayRepository,
                                     BlockedTimeRepository blockedTimeRepository,
                                     AppointmentRepository appointmentRepository,
                                     EmployeeRepository employeeRepository,
                                     EmployeeServiceMappingRepository mappingRepository,
                                     ShopService shopService,
                                     ShopServiceManager shopServiceManager,
                                     EmployeeService employeeService,
                                     UserService userService,
                                     SlotGeneratorService slotGeneratorService,
                                     Clock clock) {
        this.shopWorkingHoursRepository = shopWorkingHoursRepository;
        this.shopBreakRepository = shopBreakRepository;
        this.employeeWorkingHoursRepository = employeeWorkingHoursRepository;
        this.employeeBreakRepository = employeeBreakRepository;
        this.shopHolidayRepository = shopHolidayRepository;
        this.employeeHolidayRepository = employeeHolidayRepository;
        this.blockedTimeRepository = blockedTimeRepository;
        this.appointmentRepository = appointmentRepository;
        this.employeeRepository = employeeRepository;
        this.mappingRepository = mappingRepository;
        this.shopService = shopService;
        this.shopServiceManager = shopServiceManager;
        this.employeeService = employeeService;
        this.userService = userService;
        this.slotGeneratorService = slotGeneratorService;
        this.clock = clock;
    }

    // -------------------------------------------------------------------------
    // Public slot generation (batch queries, zero N+1)
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AvailabilityResponse getPublicAvailability(UUID shopId, UUID serviceId, UUID employeeId, LocalDate date) {
        return getPublicAvailability(shopId, List.of(serviceId), employeeId, date);
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse getPublicAvailability(UUID shopId, List<UUID> serviceIds, UUID employeeId, LocalDate date) {
        if (serviceIds == null || serviceIds.isEmpty()) {
            throw new BadRequestException("At least one service must be selected");
        }
        List<UUID> uniqueIds = serviceIds.stream().distinct().toList();
        Shop shop = shopService.requirePublicShop(shopId);

        int totalDurationMinutes = 0;
        ShopServiceEntity primaryService = null;
        for (UUID sid : uniqueIds) {
            ShopServiceEntity svc = shopServiceManager.findByIdAndShopOrThrow(sid, shopId);
            if (!svc.isActive()) {
                throw new BadRequestException("Selected service is not currently active: " + svc.getName());
            }
            if (primaryService == null) {
                primaryService = svc;
            }
            totalDurationMinutes += svc.getDurationMinutes();
        }

        ZoneId zoneId = ZoneId.of(shop.getTimezone());
        Instant now = Instant.now(clock);
        LocalDate today = now.atZone(zoneId).toLocalDate();

        if (date.isBefore(today)) {
            return emptyAvailability(shop, primaryService, totalDurationMinutes, employeeId, date, "Cannot view availability for past dates");
        }
        if (date.isAfter(today.plusDays(shop.getMaxAdvanceBookingDays()))) {
            return emptyAvailability(shop, primaryService, totalDurationMinutes, employeeId, date,
                    "Bookings are only open up to " + shop.getMaxAdvanceBookingDays() + " days in advance");
        }

        List<Employee> candidates;
        if (employeeId != null) {
            Employee emp = employeeService.findByIdAndShopOrThrow(employeeId, shopId);
            if (!emp.isActive()) {
                return emptyAvailability(shop, primaryService, totalDurationMinutes, employeeId, date, "Selected employee is not active");
            }
            for (UUID sid : uniqueIds) {
                boolean eligible = mappingRepository.existsByEmployeeIdAndServiceIdAndShopIdAndAvailableTrue(
                        employeeId, sid, shopId);
                if (!eligible) {
                    throw new BadRequestException("Selected employee does not perform all selected services");
                }
            }
            candidates = List.of(emp);
        } else {
            candidates = uniqueIds.size() == 1
                    ? employeeRepository.findEligibleForService(shopId, uniqueIds.get(0))
                    : employeeRepository.findEligibleForAllServices(shopId, uniqueIds, uniqueIds.size());
            if (candidates.isEmpty()) {
                return emptyAvailability(shop, primaryService, totalDurationMinutes, null, date,
                        "No single staff member is available to perform all selected services");
            }
        }

        short dow = (short) date.getDayOfWeek().getValue();
        boolean isShopHoliday = shopHolidayRepository.isShopHolidayOnDate(
                shopId, date, date.getMonthValue(), date.getDayOfMonth());
        if (isShopHoliday) {
            return emptyAvailability(shop, primaryService, totalDurationMinutes, employeeId, date, "Shop is closed for a holiday");
        }

        Optional<ShopWorkingHours> shopHoursOpt = shopWorkingHoursRepository.findByShopIdAndDayOfWeek(shopId, dow);
        if (shopHoursOpt.isEmpty() || shopHoursOpt.get().isClosed()) {
            return emptyAvailability(shop, primaryService, totalDurationMinutes, employeeId, date, "Shop is closed on this day");
        }
        ShopWorkingHours shopHours = shopHoursOpt.get();

        List<UUID> candidateIds = candidates.stream().map(Employee::getId).toList();
        Instant dayStart = date.atStartOfDay(zoneId).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(zoneId).toInstant();

        // Batch load all availability inputs
        List<SlotGeneratorService.LocalTimeWindow> shopBreaks = shopBreakRepository
                .findByShopIdAndDayOfWeekOrderByStartTimeAsc(shopId, dow)
                .stream()
                .map(b -> new SlotGeneratorService.LocalTimeWindow(b.getStartTime(), b.getEndTime()))
                .toList();

        Map<UUID, Boolean> empNotWorkingMap = new HashMap<>();
        Map<UUID, SlotGeneratorService.LocalTimeWindow> empWindows = new HashMap<>();
        for (EmployeeWorkingHours ewh : employeeWorkingHoursRepository.findByEmployeeIdInAndDayOfWeek(candidateIds, dow)) {
            UUID empId = ewh.getEmployee().getId();
            if (!ewh.isWorking()) {
                empNotWorkingMap.put(empId, true);
            } else {
                empWindows.put(empId, new SlotGeneratorService.LocalTimeWindow(ewh.getStartTime(), ewh.getEndTime()));
            }
        }

        Map<UUID, List<SlotGeneratorService.LocalTimeWindow>> empBreaks = new HashMap<>();
        for (EmployeeBreak eb : employeeBreakRepository.findByEmployeeIdInAndDayOfWeekOrderByStartTimeAsc(candidateIds, dow)) {
            empBreaks.computeIfAbsent(eb.getEmployee().getId(), k -> new ArrayList<>())
                    .add(new SlotGeneratorService.LocalTimeWindow(eb.getStartTime(), eb.getEndTime()));
        }

        Set<UUID> empHolidays = new HashSet<>();
        for (EmployeeHoliday eh : employeeHolidayRepository.findByEmployeeIdInAndHolidayDate(candidateIds, date)) {
            empHolidays.add(eh.getEmployee().getId());
        }

        List<SlotGeneratorService.TimeInterval> shopBlocked = new ArrayList<>();
        Map<UUID, List<SlotGeneratorService.TimeInterval>> empBlocked = new HashMap<>();
        for (BlockedTime bt : blockedTimeRepository.findOverlappingForShopAndEmployees(shopId, candidateIds, dayStart, dayEnd)) {
            SlotGeneratorService.TimeInterval interval = new SlotGeneratorService.TimeInterval(bt.getStartTime(), bt.getEndTime());
            if (bt.getEmployee() == null) {
                shopBlocked.add(interval);
            } else {
                empBlocked.computeIfAbsent(bt.getEmployee().getId(), k -> new ArrayList<>()).add(interval);
            }
        }

        Map<UUID, List<SlotGeneratorService.TimeInterval>> empAppointments = new HashMap<>();
        for (Appointment appt : appointmentRepository.findConfirmedOverlappingForEmployees(candidateIds, dayStart, dayEnd)) {
            empAppointments.computeIfAbsent(appt.getEmployee().getId(), k -> new ArrayList<>())
                    .add(new SlotGeneratorService.TimeInterval(appt.getStartTime(), appt.getEndTime()));
        }

        SlotGeneratorService.SlotGenerationInput input = new SlotGeneratorService.SlotGenerationInput(
                date, zoneId, now,
                totalDurationMinutes,
                shop.getSlotIntervalMinutes(),
                shop.getMinBookingLeadMinutes(),
                shop.getMaxAdvanceBookingDays(),
                false,
                false,
                new SlotGeneratorService.LocalTimeWindow(shopHours.getOpenTime(), shopHours.getCloseTime()),
                shopBreaks,
                candidateIds,
                empNotWorkingMap,
                empWindows,
                empBreaks,
                empHolidays,
                shopBlocked,
                empBlocked,
                empAppointments
        );

        List<TimeSlotResponse> slots = slotGeneratorService.generateSlots(input);
        String msg = slots.isEmpty() ? "No available slots for the selected date" : null;
        return new AvailabilityResponse(
                shop.getId(), primaryService.getId(), employeeId, date,
                shop.getTimezone(), totalDurationMinutes, shop.getSlotIntervalMinutes(), msg, slots
        );
    }

    /**
     * Re-validates an employee's full schedule & conflicts for an exact UTC interval.
     * Intended to be invoked inside a PESSIMISTIC_WRITE employee lock prior to booking/rescheduling.
     */
    @Transactional(readOnly = true)
    public boolean isEmployeeScheduleOpenForSlot(Shop shop, Employee employee, Instant startTime, Instant endTime,
                                                 UUID excludeAppointmentId) {
        ZoneId zoneId = ZoneId.of(shop.getTimezone());
        LocalDate date = startTime.atZone(zoneId).toLocalDate();
        short dow = (short) date.getDayOfWeek().getValue();

        boolean shopHoliday = shopHolidayRepository.isShopHolidayOnDate(
                shop.getId(), date, date.getMonthValue(), date.getDayOfMonth());
        Optional<ShopWorkingHours> shopHoursOpt = shopWorkingHoursRepository.findByShopIdAndDayOfWeek(shop.getId(), dow);
        boolean shopClosed = shopHoursOpt.isEmpty() || shopHoursOpt.get().isClosed();
        SlotGeneratorService.LocalTimeWindow shopWindow = shopClosed ? null
                : new SlotGeneratorService.LocalTimeWindow(shopHoursOpt.get().getOpenTime(), shopHoursOpt.get().getCloseTime());

        List<SlotGeneratorService.LocalTimeWindow> shopBreaks = shopBreakRepository
                .findByShopIdAndDayOfWeekOrderByStartTimeAsc(shop.getId(), dow)
                .stream()
                .map(b -> new SlotGeneratorService.LocalTimeWindow(b.getStartTime(), b.getEndTime()))
                .toList();

        boolean empHoliday = employeeHolidayRepository.existsByEmployeeIdAndHolidayDate(employee.getId(), date);
        Optional<EmployeeWorkingHours> empHoursOpt = employeeWorkingHoursRepository
                .findByEmployeeIdAndDayOfWeek(employee.getId(), dow);
        boolean empNotWorking = empHoursOpt.isPresent() && !empHoursOpt.get().isWorking();
        SlotGeneratorService.LocalTimeWindow empWindow = empHoursOpt
                .filter(EmployeeWorkingHours::isWorking)
                .map(h -> new SlotGeneratorService.LocalTimeWindow(h.getStartTime(), h.getEndTime()))
                .orElse(null);

        List<SlotGeneratorService.LocalTimeWindow> empBreaks = employeeBreakRepository
                .findByEmployeeIdInAndDayOfWeekOrderByStartTimeAsc(List.of(employee.getId()), dow)
                .stream()
                .map(b -> new SlotGeneratorService.LocalTimeWindow(b.getStartTime(), b.getEndTime()))
                .toList();

        boolean hasBlock = blockedTimeRepository.existsOverlapping(shop.getId(), employee.getId(), startTime, endTime);
        boolean hasApptConflict = excludeAppointmentId == null
                ? appointmentRepository.existsConfirmedOverlap(employee.getId(), startTime, endTime)
                : appointmentRepository.existsConfirmedOverlapExcluding(employee.getId(), excludeAppointmentId, startTime, endTime);

        return slotGeneratorService.isEmployeeIntervalAvailable(
                startTime, endTime, zoneId,
                shopClosed, shopHoliday, shopWindow, shopBreaks,
                empHoliday, empNotWorking, empWindow, empBreaks,
                hasBlock ? List.of(new SlotGeneratorService.TimeInterval(startTime, endTime)) : List.of(),
                hasApptConflict ? List.of(new SlotGeneratorService.TimeInterval(startTime, endTime)) : List.of()
        );
    }

    // -------------------------------------------------------------------------
    // Shop working hours
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ShopWorkingHoursResponse> getShopWorkingHours(UserPrincipal actor, UUID shopId) {
        shopService.requireOwnedShop(actor, shopId);
        return shopWorkingHoursRepository.findByShopIdOrderByDayOfWeekAsc(shopId).stream()
                .map(this::toShopHoursResponse).toList();
    }

    @Transactional
    public List<ShopWorkingHoursResponse> saveShopWorkingHours(UserPrincipal actor, UUID shopId,
                                                               List<WorkingHoursEntryRequest> entries) {
        Shop shop = shopService.requireOwnedShop(actor, shopId);
        if (entries == null || entries.isEmpty()) {
            throw new BadRequestException("Working hours entries are required");
        }
        Set<Integer> seenDays = new HashSet<>();
        List<ShopWorkingHours> saved = new ArrayList<>();
        for (WorkingHoursEntryRequest req : entries) {
            if (!seenDays.add(req.dayOfWeek())) {
                throw new BadRequestException("Duplicate dayOfWeek in request: " + req.dayOfWeek());
            }
            boolean closed = Boolean.TRUE.equals(req.closed());
            if (!closed) {
                if (req.openTime() == null || req.closeTime() == null || !req.closeTime().isAfter(req.openTime())) {
                    throw new BadRequestException("Open day " + req.dayOfWeek() + " requires openTime < closeTime");
                }
            }
            ShopWorkingHours entity = shopWorkingHoursRepository
                    .findByShopIdAndDayOfWeek(shopId, req.dayOfWeek().shortValue())
                    .orElseGet(() -> new ShopWorkingHours(shop, req.dayOfWeek(), null, null, closed));
            entity.setClosed(closed);
            entity.setOpenTime(closed ? null : req.openTime());
            entity.setCloseTime(closed ? null : req.closeTime());
            saved.add(shopWorkingHoursRepository.save(entity));
        }
        return shopWorkingHoursRepository.findByShopIdOrderByDayOfWeekAsc(shopId).stream()
                .map(this::toShopHoursResponse).toList();
    }

    // -------------------------------------------------------------------------
    // Shop breaks
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<BreakResponse> getShopBreaks(UserPrincipal actor, UUID shopId) {
        shopService.requireOwnedShop(actor, shopId);
        return shopBreakRepository.findByShopIdOrderByDayOfWeekAscStartTimeAsc(shopId).stream()
                .map(b -> new BreakResponse(b.getId(), shopId, b.getDayOfWeek(), b.getStartTime(), b.getEndTime(), b.getLabel()))
                .toList();
    }

    @Transactional
    public BreakResponse addShopBreak(UserPrincipal actor, UUID shopId, BreakRequest req) {
        Shop shop = shopService.requireOwnedShop(actor, shopId);
        validateTimeRange(req.startTime().isBefore(req.endTime()), "Break endTime must be after startTime");
        ShopBreak brk = shopBreakRepository.save(new ShopBreak(shop, req.dayOfWeek(), req.startTime(), req.endTime(), blankToNull(req.label())));
        return new BreakResponse(brk.getId(), shopId, brk.getDayOfWeek(), brk.getStartTime(), brk.getEndTime(), brk.getLabel());
    }

    @Transactional
    public void deleteShopBreak(UserPrincipal actor, UUID shopId, UUID breakId) {
        shopService.requireOwnedShop(actor, shopId);
        ShopBreak brk = shopBreakRepository.findByIdAndShopId(breakId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop break not found"));
        shopBreakRepository.delete(brk);
    }

    // -------------------------------------------------------------------------
    // Shop holidays
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<HolidayResponse> getShopHolidays(UserPrincipal actor, UUID shopId) {
        shopService.requireOwnedShop(actor, shopId);
        return shopHolidayRepository.findByShopIdOrderByHolidayDateAsc(shopId).stream()
                .map(h -> new HolidayResponse(h.getId(), shopId, h.getHolidayDate(), h.getReason(), h.isRecurringYearly()))
                .toList();
    }

    @Transactional
    public HolidayResponse addShopHoliday(UserPrincipal actor, UUID shopId, HolidayRequest req) {
        Shop shop = shopService.requireOwnedShop(actor, shopId);
        if (shopHolidayRepository.findByShopIdAndHolidayDate(shopId, req.holidayDate()).isPresent()) {
            throw new ConflictException("Holiday already configured for " + req.holidayDate());
        }
        ShopHoliday holiday = shopHolidayRepository.save(new ShopHoliday(
                shop, req.holidayDate(), blankToNull(req.reason()), Boolean.TRUE.equals(req.recurringYearly())
        ));
        return new HolidayResponse(holiday.getId(), shopId, holiday.getHolidayDate(), holiday.getReason(), holiday.isRecurringYearly());
    }

    @Transactional
    public void deleteShopHoliday(UserPrincipal actor, UUID shopId, UUID holidayId) {
        shopService.requireOwnedShop(actor, shopId);
        ShopHoliday holiday = shopHolidayRepository.findByIdAndShopId(holidayId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop holiday not found"));
        shopHolidayRepository.delete(holiday);
    }

    // -------------------------------------------------------------------------
    // Blocked times (shop-wide or employee-specific)
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<BlockedTimeResponse> getBlockedTimes(UserPrincipal actor, UUID shopId) {
        shopService.requireOwnedShop(actor, shopId);
        return blockedTimeRepository.findByShopIdOrderByStartTimeAsc(shopId).stream()
                .map(this::toBlockedTimeResponse).toList();
    }

    @Transactional
    public BlockedTimeResponse addBlockedTime(UserPrincipal actor, UUID shopId, BlockedTimeRequest req) {
        Shop shop = shopService.requireOwnedShop(actor, shopId);
        validateTimeRange(req.endTime().isAfter(req.startTime()), "Blocked time endTime must be after startTime");
        Employee emp = req.employeeId() == null ? null : employeeService.findByIdAndShopOrThrow(req.employeeId(), shopId);
        User creator = userService.findByIdOrThrow(actor.getId());
        BlockedTime saved = blockedTimeRepository.save(new BlockedTime(
                shop, emp, req.startTime(), req.endTime(), blankToNull(req.reason()), creator
        ));
        return toBlockedTimeResponse(saved);
    }

    @Transactional
    public void deleteBlockedTime(UserPrincipal actor, UUID shopId, UUID blockedTimeId) {
        shopService.requireOwnedShop(actor, shopId);
        BlockedTime bt = blockedTimeRepository.findByIdAndShopId(blockedTimeId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Blocked time not found"));
        blockedTimeRepository.delete(bt);
    }

    // -------------------------------------------------------------------------
    // Employee working hours
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<EmployeeWorkingHoursResponse> getEmployeeWorkingHours(UserPrincipal actor, UUID shopId, UUID employeeId) {
        shopService.requireOwnedShop(actor, shopId);
        employeeService.findByIdAndShopOrThrow(employeeId, shopId);
        return employeeWorkingHoursRepository.findByEmployeeIdOrderByDayOfWeekAsc(employeeId).stream()
                .map(this::toEmployeeHoursResponse).toList();
    }

    @Transactional
    public List<EmployeeWorkingHoursResponse> saveEmployeeWorkingHours(UserPrincipal actor, UUID shopId, UUID employeeId,
                                                                       List<EmployeeWorkingHoursEntryRequest> entries) {
        shopService.requireOwnedShop(actor, shopId);
        Employee employee = employeeService.findByIdAndShopOrThrow(employeeId, shopId);
        if (entries == null || entries.isEmpty()) {
            throw new BadRequestException("Employee working hours entries are required");
        }
        Set<Integer> seenDays = new HashSet<>();
        for (EmployeeWorkingHoursEntryRequest req : entries) {
            if (!seenDays.add(req.dayOfWeek())) {
                throw new BadRequestException("Duplicate dayOfWeek in request: " + req.dayOfWeek());
            }
            boolean working = Boolean.TRUE.equals(req.working());
            if (working) {
                if (req.startTime() == null || req.endTime() == null || !req.endTime().isAfter(req.startTime())) {
                    throw new BadRequestException("Working day " + req.dayOfWeek() + " requires startTime < endTime");
                }
            }
            EmployeeWorkingHours entity = employeeWorkingHoursRepository
                    .findByEmployeeIdAndDayOfWeek(employeeId, req.dayOfWeek().shortValue())
                    .orElseGet(() -> new EmployeeWorkingHours(employee, req.dayOfWeek(), null, null, working));
            entity.setWorking(working);
            entity.setStartTime(working ? req.startTime() : null);
            entity.setEndTime(working ? req.endTime() : null);
            employeeWorkingHoursRepository.save(entity);
        }
        return employeeWorkingHoursRepository.findByEmployeeIdOrderByDayOfWeekAsc(employeeId).stream()
                .map(this::toEmployeeHoursResponse).toList();
    }

    // -------------------------------------------------------------------------
    // Employee breaks
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<BreakResponse> getEmployeeBreaks(UserPrincipal actor, UUID shopId, UUID employeeId) {
        shopService.requireOwnedShop(actor, shopId);
        employeeService.findByIdAndShopOrThrow(employeeId, shopId);
        return employeeBreakRepository.findByEmployeeIdOrderByDayOfWeekAscStartTimeAsc(employeeId).stream()
                .map(b -> new BreakResponse(b.getId(), employeeId, b.getDayOfWeek(), b.getStartTime(), b.getEndTime(), b.getLabel()))
                .toList();
    }

    @Transactional
    public BreakResponse addEmployeeBreak(UserPrincipal actor, UUID shopId, UUID employeeId, BreakRequest req) {
        shopService.requireOwnedShop(actor, shopId);
        Employee employee = employeeService.findByIdAndShopOrThrow(employeeId, shopId);
        validateTimeRange(req.startTime().isBefore(req.endTime()), "Break endTime must be after startTime");
        EmployeeBreak brk = employeeBreakRepository.save(
                new EmployeeBreak(employee, req.dayOfWeek(), req.startTime(), req.endTime(), blankToNull(req.label())));
        return new BreakResponse(brk.getId(), employeeId, brk.getDayOfWeek(), brk.getStartTime(), brk.getEndTime(), brk.getLabel());
    }

    @Transactional
    public void deleteEmployeeBreak(UserPrincipal actor, UUID shopId, UUID employeeId, UUID breakId) {
        shopService.requireOwnedShop(actor, shopId);
        employeeService.findByIdAndShopOrThrow(employeeId, shopId);
        EmployeeBreak brk = employeeBreakRepository.findByIdAndEmployeeId(breakId, employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee break not found"));
        employeeBreakRepository.delete(brk);
    }

    // -------------------------------------------------------------------------
    // Employee holidays
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<HolidayResponse> getEmployeeHolidays(UserPrincipal actor, UUID shopId, UUID employeeId) {
        shopService.requireOwnedShop(actor, shopId);
        employeeService.findByIdAndShopOrThrow(employeeId, shopId);
        return employeeHolidayRepository.findByEmployeeIdOrderByHolidayDateAsc(employeeId).stream()
                .map(h -> new HolidayResponse(h.getId(), employeeId, h.getHolidayDate(), h.getReason(), false))
                .toList();
    }

    @Transactional
    public HolidayResponse addEmployeeHoliday(UserPrincipal actor, UUID shopId, UUID employeeId, HolidayRequest req) {
        shopService.requireOwnedShop(actor, shopId);
        Employee employee = employeeService.findByIdAndShopOrThrow(employeeId, shopId);
        if (employeeHolidayRepository.findByEmployeeIdAndHolidayDate(employeeId, req.holidayDate()).isPresent()) {
            throw new ConflictException("Employee holiday already configured for " + req.holidayDate());
        }
        EmployeeHoliday holiday = employeeHolidayRepository.save(
                new EmployeeHoliday(employee, req.holidayDate(), blankToNull(req.reason())));
        return new HolidayResponse(holiday.getId(), employeeId, holiday.getHolidayDate(), holiday.getReason(), false);
    }

    @Transactional
    public void deleteEmployeeHoliday(UserPrincipal actor, UUID shopId, UUID employeeId, UUID holidayId) {
        shopService.requireOwnedShop(actor, shopId);
        employeeService.findByIdAndShopOrThrow(employeeId, shopId);
        EmployeeHoliday holiday = employeeHolidayRepository.findByIdAndEmployeeId(holidayId, employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee holiday not found"));
        employeeHolidayRepository.delete(holiday);
    }

    private AvailabilityResponse emptyAvailability(Shop shop, ShopServiceEntity service, int durationMinutes,
                                                   UUID employeeId, LocalDate date, String message) {
        return new AvailabilityResponse(
                shop.getId(), service.getId(), employeeId, date,
                shop.getTimezone(), durationMinutes, shop.getSlotIntervalMinutes(),
                message, List.of()
        );
    }

    private ShopWorkingHoursResponse toShopHoursResponse(ShopWorkingHours h) {
        return new ShopWorkingHoursResponse(h.getId(), h.getShop().getId(), h.getDayOfWeek(),
                h.getOpenTime(), h.getCloseTime(), h.isClosed());
    }

    private EmployeeWorkingHoursResponse toEmployeeHoursResponse(EmployeeWorkingHours h) {
        return new EmployeeWorkingHoursResponse(h.getId(), h.getEmployee().getId(), h.getDayOfWeek(),
                h.getStartTime(), h.getEndTime(), h.isWorking());
    }

    private BlockedTimeResponse toBlockedTimeResponse(BlockedTime bt) {
        return new BlockedTimeResponse(
                bt.getId(), bt.getShop().getId(),
                bt.getEmployee() != null ? bt.getEmployee().getId() : null,
                bt.getEmployee() != null ? bt.getEmployee().getFullName() : null,
                bt.getStartTime(), bt.getEndTime(), bt.getReason(), bt.getCreatedAt()
        );
    }

    private void validateTimeRange(boolean valid, String message) {
        if (!valid) {
            throw new BadRequestException(message);
        }
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
