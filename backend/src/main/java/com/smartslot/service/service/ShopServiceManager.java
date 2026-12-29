package com.smartslot.service.service;

import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.security.UserPrincipal;
import com.smartslot.service.dto.ShopServiceRequest;
import com.smartslot.service.dto.ShopServiceResponse;
import com.smartslot.service.entity.ShopServiceEntity;
import com.smartslot.service.repository.ShopServiceRepository;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.service.ShopService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ShopServiceManager {

    private final ShopServiceRepository serviceRepository;
    private final ShopService shopService;

    public ShopServiceManager(ShopServiceRepository serviceRepository, ShopService shopService) {
        this.serviceRepository = serviceRepository;
        this.shopService = shopService;
    }

    @Transactional(readOnly = true)
    public List<ShopServiceResponse> listPublicByShop(UUID shopId) {
        shopService.requirePublicShop(shopId);
        return serviceRepository.findByShopIdAndActiveTrueOrderByNameAsc(shopId)
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ShopServiceResponse> listOwnerByShop(UserPrincipal actor, UUID shopId) {
        shopService.requireOwnedShop(actor, shopId);
        return serviceRepository.findByShopIdOrderByNameAsc(shopId)
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public ShopServiceResponse create(UserPrincipal actor, UUID shopId, ShopServiceRequest req) {
        Shop shop = shopService.requireOwnedShop(actor, shopId);
        ShopServiceEntity entity = new ShopServiceEntity(
                shop, req.name().trim(),
                req.description() == null || req.description().isBlank() ? null : req.description().trim(),
                req.price(), req.durationMinutes()
        );
        if (req.active() != null) {
            entity.setActive(req.active());
        }
        return toResponse(serviceRepository.save(entity));
    }

    @Transactional
    public ShopServiceResponse update(UserPrincipal actor, UUID shopId, UUID serviceId, ShopServiceRequest req) {
        shopService.requireOwnedShop(actor, shopId);
        ShopServiceEntity entity = findByIdAndShopOrThrow(serviceId, shopId);
        entity.setName(req.name().trim());
        entity.setDescription(req.description() == null || req.description().isBlank() ? null : req.description().trim());
        entity.setPrice(req.price());
        entity.setDurationMinutes(req.durationMinutes());
        if (req.active() != null) {
            entity.setActive(req.active());
        }
        return toResponse(serviceRepository.save(entity));
    }

    @Transactional
    public ShopServiceResponse setActive(UserPrincipal actor, UUID shopId, UUID serviceId, boolean active) {
        shopService.requireOwnedShop(actor, shopId);
        ShopServiceEntity entity = findByIdAndShopOrThrow(serviceId, shopId);
        entity.setActive(active);
        return toResponse(serviceRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public ShopServiceEntity findByIdAndShopOrThrow(UUID serviceId, UUID shopId) {
        return serviceRepository.findByIdAndShopId(serviceId, shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found in this shop"));
    }

    public ShopServiceResponse toResponse(ShopServiceEntity s) {
        return new ShopServiceResponse(
                s.getId(), s.getShop().getId(), s.getName(),
                s.getDescription(), s.getPrice(), s.getDurationMinutes(), s.isActive()
        );
    }
}
