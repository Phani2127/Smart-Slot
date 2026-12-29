package com.smartslot.employee.service;

import com.smartslot.employee.dto.AssignServiceRequest;
import com.smartslot.employee.dto.EmployeeRequest;
import com.smartslot.employee.dto.EmployeeResponse;
import com.smartslot.employee.entity.Employee;
import com.smartslot.employee.entity.EmployeeServiceId;
import com.smartslot.employee.entity.EmployeeServiceMapping;
import com.smartslot.employee.repository.EmployeeRepository;
import com.smartslot.employee.repository.EmployeeServiceMappingRepository;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.security.UserPrincipal;
import com.smartslot.service.entity.ShopServiceEntity;
import com.smartslot.service.service.ShopServiceManager;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import com.smartslot.staffportal.repository.EmployeeSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final EmployeeServiceMappingRepository mappingRepository;
    private final EmployeeSessionRepository sessionRepository;
    private final ShopService shopService;
    private final ShopServiceManager shopServiceManager;

    public EmployeeService(EmployeeRepository employeeRepository,
                           EmployeeServiceMappingRepository mappingRepository,
                           EmployeeSessionRepository sessionRepository,
                           ShopService shopService,
                           ShopServiceManager shopServiceManager) {
        this.employeeRepository = employeeRepository;
        this.mappingRepository = mappingRepository;
        this.sessionRepository = sessionRepository;
        this.shopService = shopService;
        this.shopServiceManager = shopServiceManager;
    }

    @Transactional(readOnly = true)
    public List<EmployeeResponse> listPublicByShop(UUID shopId) {
        shopService.requirePublicShop(shopId);
        List<Employee> employees = employeeRepository.findByShopIdAndActiveTrueOrderByFullNameAsc(shopId);
        return mapWithServices(shopId, employees, false);
    }

    @Transactional(readOnly = true)
    public List<EmployeeResponse> listOwnerByShop(UserPrincipal actor, UUID shopId) {
        shopService.requireOwnedShop(actor, shopId);
        List<Employee> employees = employeeRepository.findByShopIdOrderByFullNameAsc(shopId);
        return mapWithServices(shopId, employees, true);
    }

    @Transactional
    public EmployeeResponse create(UserPrincipal actor, UUID shopId, EmployeeRequest req) {
        Shop shop = shopService.requireOwnedShop(actor, shopId);
        Employee emp = new Employee(
                shop, req.fullName().trim(), blankToNull(req.title()),
                blankToNull(req.phone()), blankToNull(req.email())
        );
        emp.setAvatarUrl(blankToNull(req.avatarUrl()));
        if (req.active() != null) emp.setActive(req.active());
        return toResponse(employeeRepository.save(emp), List.of());
    }

    @Transactional
    public EmployeeResponse update(UserPrincipal actor, UUID shopId, UUID employeeId, EmployeeRequest req) {
        shopService.requireOwnedShop(actor, shopId);
        Employee emp = findByIdAndShopOrThrow(employeeId, shopId);
        emp.setFullName(req.fullName().trim());
        emp.setTitle(blankToNull(req.title()));
        emp.setPhone(blankToNull(req.phone()));
        emp.setEmail(blankToNull(req.email()));
        emp.setAvatarUrl(blankToNull(req.avatarUrl()));
        if (req.active() != null) emp.setActive(req.active());
        Employee saved = employeeRepository.save(emp);
        return toResponse(saved, loadServicesForEmployee(employeeId));
    }

    @Transactional
    public EmployeeResponse assignService(UserPrincipal actor, UUID shopId, UUID employeeId, AssignServiceRequest req) {
        Shop shop = shopService.requireOwnedShop(actor, shopId);
        Employee emp = findByIdAndShopOrThrow(employeeId, shopId);
        ShopServiceEntity svc = shopServiceManager.findByIdAndShopOrThrow(req.serviceId(), shopId);
        boolean available = req.available() == null || req.available();

        EmployeeServiceId pk = new EmployeeServiceId(employeeId, svc.getId());
        EmployeeServiceMapping mapping = mappingRepository.findById(pk)
                .orElseGet(() -> new EmployeeServiceMapping(emp, svc, shop, available));
        mapping.setAvailable(available);
        mappingRepository.save(mapping);
        return toResponse(emp, loadServicesForEmployee(employeeId));
    }

    @Transactional
    public void removeService(UserPrincipal actor, UUID shopId, UUID employeeId, UUID serviceId) {
        shopService.requireOwnedShop(actor, shopId);
        findByIdAndShopOrThrow(employeeId, shopId);
        mappingRepository.deleteByEmployeeIdAndServiceId(employeeId, serviceId);
    }

    @Transactional
    public EmployeeResponse regeneratePortalLink(UserPrincipal actor, UUID shopId, UUID employeeId) {
        shopService.requireOwnedShop(actor, shopId);
        Employee emp = findByIdAndShopOrThrow(employeeId, shopId);
        emp.setPortalToken(Employee.generatePortalToken());
        emp = employeeRepository.save(emp);
        sessionRepository.revokeAllActiveByEmployeeId(emp.getId(), Instant.now());
        return toResponse(emp, loadServicesForEmployee(employeeId), true);
    }

    @Transactional(readOnly = true)
    public Employee findByIdAndShopOrThrow(UUID employeeId, UUID shopId) {
        return employeeRepository.findByIdAndShopId(employeeId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found in this shop"));
    }

    private List<EmployeeResponse> mapWithServices(UUID shopId, List<Employee> employees, boolean includePortalToken) {
        Map<UUID, List<EmployeeResponse.AssignedServiceInfo>> byEmp = mappingRepository.findByShopId(shopId)
                .stream()
                .collect(Collectors.groupingBy(
                        m -> m.getEmployee().getId(),
                        Collectors.mapping(m -> new EmployeeResponse.AssignedServiceInfo(
                                m.getService().getId(), m.getService().getName(), m.isAvailable()
                        ), Collectors.toList())
                ));
        return employees.stream()
                .map(e -> toResponse(e, byEmp.getOrDefault(e.getId(), List.of()), includePortalToken))
                .toList();
    }

    private List<EmployeeResponse.AssignedServiceInfo> loadServicesForEmployee(UUID employeeId) {
        return mappingRepository.findByEmployeeId(employeeId).stream()
                .map(m -> new EmployeeResponse.AssignedServiceInfo(
                        m.getService().getId(), m.getService().getName(), m.isAvailable()
                )).toList();
    }

    private EmployeeResponse toResponse(Employee e, List<EmployeeResponse.AssignedServiceInfo> services) {
        return toResponse(e, services, true);
    }

    private EmployeeResponse toResponse(Employee e,
                                        List<EmployeeResponse.AssignedServiceInfo> services,
                                        boolean includePortalToken) {
        return new EmployeeResponse(
                e.getId(), e.getShop().getId(), e.getFullName(), e.getTitle(),
                e.getPhone(), e.getEmail(), e.getAvatarUrl(), e.isActive(),
                includePortalToken ? e.getPortalToken() : null,
                services
        );
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
