package com.smartslot.shop.service;

import com.smartslot.category.entity.Category;
import com.smartslot.category.service.CategoryService;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.security.OwnershipValidator;
import com.smartslot.security.UserPrincipal;
import com.smartslot.service.repository.ShopServiceRepository;
import com.smartslot.shop.dto.ShopDetailResponse;
import com.smartslot.shop.dto.ShopImageResponse;
import com.smartslot.shop.dto.ShopRequest;
import com.smartslot.shop.dto.ShopSummaryResponse;
import com.smartslot.shop.entity.ApprovalStatus;
import com.smartslot.shop.entity.Shop;
import com.smartslot.shop.entity.ShopImage;
import com.smartslot.shop.repository.ShopImageRepository;
import com.smartslot.shop.repository.ShopRepository;
import com.smartslot.storage.StorageService;
import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.repository.UserRepository;
import com.smartslot.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ShopService {

    private static final Set<Integer> ALLOWED_INTERVALS = Set.of(5, 10, 15, 20, 30, 60);
    private static final double DEFAULT_RADIUS_METERS = 1000.0;
    private static final double MAX_RADIUS_METERS = 50000.0;

    private final ShopRepository shopRepository;
    private final ShopImageRepository shopImageRepository;
    private final ShopServiceRepository shopServiceRepository;
    private final CategoryService categoryService;
    private final UserService userService;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final OwnershipValidator ownershipValidator;
    private final StorageService storageService;

    public ShopService(ShopRepository shopRepository,
                       ShopImageRepository shopImageRepository,
                       ShopServiceRepository shopServiceRepository,
                       CategoryService categoryService,
                       UserService userService,
                       UserRepository userRepository,
                       NotificationService notificationService,
                       OwnershipValidator ownershipValidator,
                       StorageService storageService) {
        this.shopRepository = shopRepository;
        this.shopImageRepository = shopImageRepository;
        this.shopServiceRepository = shopServiceRepository;
        this.categoryService = categoryService;
        this.userService = userService;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.ownershipValidator = ownershipValidator;
        this.storageService = storageService;
    }

    @Transactional
    public ShopDetailResponse createShop(UserPrincipal ownerPrincipal, ShopRequest req) {
        User owner = userService.findByIdOrThrow(ownerPrincipal.getId());
        Category category = categoryService.findByIdOrThrow(req.categoryId());
        validateTimezoneAndInterval(req.timezone(), req.slotIntervalMinutes());

        Shop shop = new Shop(
                owner, category, req.name().trim(),
                req.addressLine().trim(), req.area().trim(), req.city().trim(),
                req.state().trim(), req.postalCode().trim(),
                req.latitude(), req.longitude()
        );
        applyOptionalFields(shop, req);
        shop.setApprovalStatus(ApprovalStatus.PENDING);
        shop.setActive(true);
        Shop saved = shopRepository.save(shop);
        notifyAdminsPendingApproval(saved, false);
        return toDetailResponse(saved);
    }

    @Transactional
    public ShopDetailResponse updateShop(UserPrincipal actor, UUID shopId, ShopRequest req) {
        Shop shop = findByIdOrThrow(shopId);
        ownershipValidator.requireOwnerOrAdmin(actor, shop.getOwner().getId(), "shop");
        validateTimezoneAndInterval(req.timezone(), req.slotIntervalMinutes());

        Category category = categoryService.findByIdOrThrow(req.categoryId());
        shop.setCategory(category);
        shop.setName(req.name().trim());
        shop.setAddressLine(req.addressLine().trim());
        shop.setArea(req.area().trim());
        shop.setCity(req.city().trim());
        shop.setState(req.state().trim());
        shop.setPostalCode(req.postalCode().trim());
        shop.setLatitude(req.latitude());
        shop.setLongitude(req.longitude());
        applyOptionalFields(shop, req);

        if (req.active() != null) {
            shop.setActive(req.active());
        }
        // Allow owner to resubmit a rejected shop back to PENDING
        boolean resubmitted = false;
        if (shop.getApprovalStatus() == ApprovalStatus.REJECTED) {
            shop.setApprovalStatus(ApprovalStatus.PENDING);
            shop.setRejectionReason(null);
            resubmitted = true;
        }
        Shop saved = shopRepository.save(shop);
        if (resubmitted) {
            notifyAdminsPendingApproval(saved, true);
        }
        return toDetailResponse(saved);
    }

    private void notifyAdminsPendingApproval(Shop shop, boolean resubmitted) {
        List<User> admins = userRepository.findByRoleAndActiveTrueAndBlockedFalse(Role.ADMIN);
        if (admins.isEmpty()) {
            return;
        }
        String title = resubmitted ? "Shop Resubmitted for Approval" : "New Shop Pending Approval";
        String action = resubmitted ? "resubmitted" : "registered";
        String message = shop.getOwner().getFullName() + " " + action + " \"" + shop.getName()
                + "\" (" + shop.getArea() + ", " + shop.getCity() + "). Please review and approve or reject.";
        for (User admin : admins) {
            notificationService.notifyUser(
                    admin,
                    NotificationType.SHOP_PENDING_APPROVAL,
                    title,
                    message,
                    "SHOP",
                    shop.getId()
            );
        }
    }

    @Transactional(readOnly = true)
    public List<ShopDetailResponse> listMyShops(UUID ownerId) {
        return shopRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId)
                .stream().map(this::toDetailResponse).toList();
    }

    @Transactional(readOnly = true)
    public ShopDetailResponse getOwnerShop(UserPrincipal actor, UUID shopId) {
        Shop shop = findByIdOrThrow(shopId);
        ownershipValidator.requireOwnerOrAdmin(actor, shop.getOwner().getId(), "shop");
        return toDetailResponse(shop);
    }

    @Transactional(readOnly = true)
    public ShopDetailResponse getPublicShop(UUID shopId) {
        Shop shop = findByIdOrThrow(shopId);
        if (!shop.isPubliclyDiscoverable()) {
            throw new ResourceNotFoundException("Shop not found");
        }
        return toDetailResponse(shop);
    }

    @Transactional(readOnly = true)
    public PageResponse<ShopSummaryResponse> findNearbyShops(double lat, double lng, Double radiusMeters,
                                                           UUID categoryId, BigDecimal minRating,
                                                           BigDecimal maxPrice, String query,
                                                           int page, int size) {
        return findNearbyShops(lat, lng, radiusMeters, false, categoryId, minRating, maxPrice, query, page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<ShopSummaryResponse> findNearbyShops(double lat, double lng, Double radiusMeters,
                                                           boolean anyDistance,
                                                           UUID categoryId, BigDecimal minRating,
                                                           BigDecimal maxPrice, String query,
                                                           int page, int size) {
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw new BadRequestException("Invalid latitude or longitude");
        }
        int safeSize = Math.min(Math.max(size, 1), 50);
        int safePage = Math.max(page, 0);
        String cleanQuery = blankToNull(query);

        List<ShopRepository.NearbyShopProjection> rows;
        long total;
        if (anyDistance) {
            rows = shopRepository.findApprovedSortedByDistance(
                    lat, lng, categoryId, minRating, maxPrice, cleanQuery, safeSize, safePage * safeSize
            );
            total = shopRepository.countApprovedForDistance(categoryId, minRating, maxPrice, cleanQuery);
        } else {
            double effectiveRadius = radiusMeters == null ? DEFAULT_RADIUS_METERS : Math.min(Math.max(radiusMeters, 100), MAX_RADIUS_METERS);
            rows = shopRepository.findNearbyApproved(
                    lat, lng, effectiveRadius, categoryId, minRating, maxPrice, cleanQuery, safeSize, safePage * safeSize
            );
            total = shopRepository.countNearbyApproved(lat, lng, effectiveRadius, categoryId, minRating, maxPrice, cleanQuery);
        }

        List<UUID> ids = rows.stream().map(ShopRepository.NearbyShopProjection::getId).toList();
        Map<UUID, String> primaryImages = loadPrimaryImages(ids);

        List<ShopSummaryResponse> content = rows.stream()
                .map(r -> new ShopSummaryResponse(
                        r.getId(), r.getName(), r.getDescription(), r.getCategoryId(), r.getCategoryName(),
                        r.getAddressLine(), r.getArea(), r.getCity(), r.getState(), r.getPostalCode(),
                        r.getLatitude(), r.getLongitude(), r.getAvgRating(),
                        r.getReviewCount() == null ? 0 : r.getReviewCount(),
                        r.getDistanceMeters(), r.getMinPrice(), primaryImages.get(r.getId())
                )).toList();

        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PageResponse<>(content, safePage, safeSize, total, totalPages, safePage == 0, safePage + 1 >= totalPages);
    }

    @Transactional(readOnly = true)
    public PageResponse<ShopSummaryResponse> searchShopsFallback(UUID categoryId, BigDecimal minRating,
                                                               BigDecimal maxPrice, String area,
                                                               String query, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        int safePage = Math.max(page, 0);
        Page<Shop> shopPage = shopRepository.searchApprovedFallback(
                categoryId, minRating, maxPrice, blankToNull(area), blankToNull(query), PageRequest.of(safePage, safeSize)
        );
        List<UUID> ids = shopPage.getContent().stream().map(Shop::getId).toList();
        Map<UUID, String> primaryImages = loadPrimaryImages(ids);
        Map<UUID, BigDecimal> minPrices = loadMinPrices(ids);

        Page<ShopSummaryResponse> mapped = shopPage.map(s -> new ShopSummaryResponse(
                s.getId(), s.getName(), s.getDescription(),
                s.getCategory().getId(), s.getCategory().getName(),
                s.getAddressLine(), s.getArea(), s.getCity(), s.getState(), s.getPostalCode(),
                s.getLatitude(), s.getLongitude(), s.getAvgRating(), s.getReviewCount(),
                null, minPrices.get(s.getId()), primaryImages.get(s.getId())
        ));
        return PageResponse.from(mapped);
    }

    @Transactional
    public ShopImageResponse uploadImage(UserPrincipal actor, UUID shopId, MultipartFile file, boolean primary) {
        Shop shop = findByIdOrThrow(shopId);
        ownershipValidator.requireOwnerOrAdmin(actor, shop.getOwner().getId(), "shop");

        long existingCount = shopImageRepository.countByShopId(shopId);
        boolean shouldBePrimary = primary || existingCount == 0;
        if (shouldBePrimary) {
            clearPrimaryFlag(shopId);
        }

        StorageService.StoredFile stored = storageService.storeImage(file, "shops/" + shopId);
        ShopImage image = new ShopImage(shop, stored.publicUrl(), stored.storageKey(), shouldBePrimary, (int) existingCount);
        image = shopImageRepository.save(image);
        return new ShopImageResponse(image.getId(), image.getImageUrl(), image.isPrimary(), image.getSortOrder());
    }

    @Transactional
    public void deleteImage(UserPrincipal actor, UUID shopId, UUID imageId) {
        Shop shop = findByIdOrThrow(shopId);
        ownershipValidator.requireOwnerOrAdmin(actor, shop.getOwner().getId(), "shop");
        ShopImage image = shopImageRepository.findById(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop image not found"));
        if (!image.getShop().getId().equals(shopId)) {
            throw new ForbiddenException("Image does not belong to this shop");
        }
        storageService.delete(image.getStorageKey());
        shopImageRepository.delete(image);
    }

    @Transactional(readOnly = true)
    public Shop findByIdOrThrow(UUID shopId) {
        return shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Shop not found"));
    }

    @Transactional(readOnly = true)
    public Shop requireOwnedShop(UserPrincipal actor, UUID shopId) {
        Shop shop = findByIdOrThrow(shopId);
        ownershipValidator.requireOwnerOrAdmin(actor, shop.getOwner().getId(), "shop");
        return shop;
    }

    @Transactional(readOnly = true)
    public Shop requirePublicShop(UUID shopId) {
        Shop shop = findByIdOrThrow(shopId);
        if (!shop.isPubliclyDiscoverable()) {
            throw new ResourceNotFoundException("Shop not found or not currently available");
        }
        return shop;
    }

    @Transactional(readOnly = true)
    public List<ShopSummaryResponse> toSummaryList(List<Shop> shops) {
        if (shops == null || shops.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = shops.stream().map(Shop::getId).toList();
        Map<UUID, String> primaryImages = loadPrimaryImages(ids);
        Map<UUID, BigDecimal> minPrices = loadMinPrices(ids);
        return shops.stream()
                .map(s -> new ShopSummaryResponse(
                        s.getId(), s.getName(), s.getDescription(),
                        s.getCategory().getId(), s.getCategory().getName(),
                        s.getAddressLine(), s.getArea(), s.getCity(), s.getState(), s.getPostalCode(),
                        s.getLatitude(), s.getLongitude(), s.getAvgRating(), s.getReviewCount(),
                        null, minPrices.get(s.getId()), primaryImages.get(s.getId())
                ))
                .toList();
    }

    public ShopDetailResponse toDetailResponse(Shop s) {
        List<ShopImageResponse> images = shopImageRepository
                .findByShopIdOrderByPrimaryDescSortOrderAscCreatedAtAsc(s.getId())
                .stream()
                .map(i -> new ShopImageResponse(i.getId(), i.getImageUrl(), i.isPrimary(), i.getSortOrder()))
                .toList();
        String checkInToken = s.getApprovalStatus() == ApprovalStatus.APPROVED
                ? s.getCheckInToken()
                : null;
        return new ShopDetailResponse(
                s.getId(), s.getOwner().getId(), s.getOwner().getFullName(),
                s.getCategory().getId(), s.getCategory().getName(),
                s.getName(), s.getDescription(), s.getPhone(),
                s.getAddressLine(), s.getArea(), s.getCity(), s.getState(), s.getPostalCode(), s.getCountry(),
                s.getLatitude(), s.getLongitude(), s.getTimezone(),
                s.getSlotIntervalMinutes(), s.getMinBookingLeadMinutes(),
                s.getMaxAdvanceBookingDays(), s.getCancellationCutoffMinutes(),
                s.getApprovalStatus(), s.getRejectionReason(), s.isActive(),
                s.getAvgRating(), s.getReviewCount(), checkInToken, images, s.getCreatedAt()
        );
    }

    private void applyOptionalFields(Shop shop, ShopRequest req) {
        shop.setDescription(blankToNull(req.description()));
        shop.setPhone(blankToNull(req.phone()));
        if (req.country() != null && !req.country().isBlank()) shop.setCountry(req.country().trim());
        if (req.timezone() != null && !req.timezone().isBlank()) shop.setTimezone(req.timezone().trim());
        if (req.slotIntervalMinutes() != null) shop.setSlotIntervalMinutes(req.slotIntervalMinutes());
        if (req.minBookingLeadMinutes() != null) shop.setMinBookingLeadMinutes(req.minBookingLeadMinutes());
        if (req.maxAdvanceBookingDays() != null) shop.setMaxAdvanceBookingDays(req.maxAdvanceBookingDays());
        if (req.cancellationCutoffMinutes() != null) shop.setCancellationCutoffMinutes(req.cancellationCutoffMinutes());
    }

    private void validateTimezoneAndInterval(String timezone, Integer interval) {
        if (timezone != null && !timezone.isBlank()) {
            try {
                ZoneId.of(timezone.trim());
            } catch (Exception ex) {
                throw new BadRequestException("Invalid IANA timezone: " + timezone);
            }
        }
        if (interval != null && !ALLOWED_INTERVALS.contains(interval)) {
            throw new BadRequestException("Slot interval must be one of: 5, 10, 15, 20, 30, or 60 minutes");
        }
    }

    private void clearPrimaryFlag(UUID shopId) {
        shopImageRepository.findByShopIdOrderByPrimaryDescSortOrderAscCreatedAtAsc(shopId)
                .stream().filter(ShopImage::isPrimary).forEach(img -> {
                    img.setPrimary(false);
                    shopImageRepository.save(img);
                });
    }

    private Map<UUID, String> loadPrimaryImages(List<UUID> ids) {
        Map<UUID, String> map = new HashMap<>();
        if (ids.isEmpty()) return map;
        // Prefer primary image first; fall back to the first uploaded image if none is flagged primary
        shopImageRepository.findByShopIdInOrderByPrimaryDescSortOrderAscCreatedAtAsc(ids)
                .forEach(img -> map.putIfAbsent(img.getShop().getId(), img.getImageUrl()));
        return map;
    }

    private Map<UUID, BigDecimal> loadMinPrices(List<UUID> ids) {
        Map<UUID, BigDecimal> map = new HashMap<>();
        if (ids.isEmpty()) return map;
        for (Object[] row : shopServiceRepository.findMinPricesByShopIds(ids)) {
            map.put((UUID) row[0], (BigDecimal) row[1]);
        }
        return map;
    }

    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
