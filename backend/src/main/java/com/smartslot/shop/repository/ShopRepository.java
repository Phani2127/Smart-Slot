package com.smartslot.shop.repository;

import com.smartslot.shop.entity.ApprovalStatus;
import com.smartslot.shop.entity.Shop;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ShopRepository extends JpaRepository<Shop, UUID> {

    List<Shop> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    java.util.Optional<Shop> findByCheckInToken(String checkInToken);

    Page<Shop> findByApprovalStatus(ApprovalStatus status, Pageable pageable);

    @Query("""
            SELECT s FROM Shop s
            JOIN s.owner o
            JOIN s.category c
            WHERE s.approvalStatus = :status
              AND (LOWER(s.name) LIKE :pattern
                   OR LOWER(o.fullName) LIKE :pattern
                   OR LOWER(o.email) LIKE :pattern
                   OR LOWER(c.name) LIKE :pattern
                   OR LOWER(s.area) LIKE :pattern
                   OR LOWER(s.city) LIKE :pattern
                   OR LOWER(s.postalCode) LIKE :pattern)
            """)
    Page<Shop> searchForAdminByStatus(
            @Param("status") ApprovalStatus status,
            @Param("pattern") String pattern,
            Pageable pageable
    );

    @Query("""
            SELECT s FROM Shop s
            JOIN s.owner o
            JOIN s.category c
            WHERE LOWER(s.name) LIKE :pattern
               OR LOWER(o.fullName) LIKE :pattern
               OR LOWER(o.email) LIKE :pattern
               OR LOWER(c.name) LIKE :pattern
               OR LOWER(s.area) LIKE :pattern
               OR LOWER(s.city) LIKE :pattern
               OR LOWER(s.postalCode) LIKE :pattern
            """)
    Page<Shop> searchForAdminAllStatuses(
            @Param("pattern") String pattern,
            Pageable pageable
    );

    long countByApprovalStatus(ApprovalStatus status);

    long countByCreatedAtGreaterThanEqual(Instant since);

    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant start, Instant end);

    long countByApprovalStatusAndApprovedAtGreaterThanEqualAndApprovedAtLessThan(
            ApprovalStatus status, Instant start, Instant end);

    interface CategoryInsightProjection {
        UUID getCategoryId();
        String getCategoryName();
        Long getApprovedShops();
        Long getTotalAppointments();
    }

    @Query(value = """
            SELECT
                c.id AS categoryId,
                c.name AS categoryName,
                COUNT(DISTINCT s.id) FILTER (WHERE s.approval_status = 'APPROVED' AND s.is_active = TRUE) AS approvedShops,
                COUNT(a.id) AS totalAppointments
            FROM categories c
            LEFT JOIN shops s ON s.category_id = c.id
            LEFT JOIN appointments a ON a.shop_id = s.id AND a.start_time >= :start AND a.start_time < :end
            GROUP BY c.id, c.name
            ORDER BY totalAppointments DESC, approvedShops DESC, c.name ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<CategoryInsightProjection> findTopCategoryInsightsInRange(@Param("start") Instant start,
                                                                   @Param("end") Instant end,
                                                                   @Param("limit") int limit);

    interface TopShopProjection {
        UUID getShopId();
        String getShopName();
        String getCategoryName();
        BigDecimal getAvgRating();
        Integer getReviewCount();
        Long getTotalAppointments();
        Long getOpenComplaints();
    }

    @Query(value = """
            SELECT
                s.id AS shopId,
                s.name AS shopName,
                c.name AS categoryName,
                s.avg_rating AS avgRating,
                s.review_count AS reviewCount,
                COUNT(DISTINCT a.id) AS totalAppointments,
                COUNT(DISTINCT cp.id) FILTER (WHERE cp.status = 'OPEN') AS openComplaints
            FROM shops s
            JOIN categories c ON c.id = s.category_id
            LEFT JOIN appointments a ON a.shop_id = s.id AND a.start_time >= :start AND a.start_time < :end
            LEFT JOIN complaints cp ON cp.shop_id = s.id
            WHERE s.approval_status = 'APPROVED'
            GROUP BY s.id, s.name, c.name, s.avg_rating, s.review_count
            ORDER BY totalAppointments DESC, s.avg_rating DESC, s.name ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<TopShopProjection> findTopApprovedShopsInRange(@Param("start") Instant start,
                                                        @Param("end") Instant end,
                                                        @Param("limit") int limit);

    interface NearbyShopProjection {
        UUID getId();
        String getName();
        String getDescription();
        UUID getCategoryId();
        String getCategoryName();
        String getAddressLine();
        String getArea();
        String getCity();
        String getState();
        String getPostalCode();
        BigDecimal getLatitude();
        BigDecimal getLongitude();
        BigDecimal getAvgRating();
        Integer getReviewCount();
        Integer getDistanceMeters();
        BigDecimal getMinPrice();
    }

    /**
     * PostGIS spherical distance discovery query using ST_DWithin and ST_Distance
     * on the GiST-indexed {@code geography(POINT, 4326)} column.
     */
    @Query(value = """
            SELECT
                s.id                                AS id,
                s.name                              AS name,
                s.description                       AS description,
                c.id                                AS categoryId,
                c.name                              AS categoryName,
                s.address_line                      AS addressLine,
                s.area                              AS area,
                s.city                              AS city,
                s.state                             AS state,
                s.postal_code                       AS postalCode,
                s.latitude                          AS latitude,
                s.longitude                         AS longitude,
                s.avg_rating                        AS avgRating,
                s.review_count                      AS reviewCount,
                ROUND(ST_Distance(
                    s.location,
                    ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography
                ))::int                             AS distanceMeters,
                (SELECT MIN(ss.price) FROM shop_services ss
                 WHERE ss.shop_id = s.id AND ss.is_active = TRUE) AS minPrice
            FROM shops s
            JOIN categories c ON c.id = s.category_id
            WHERE s.approval_status = 'APPROVED'
              AND s.is_active = TRUE
              AND ST_DWithin(
                    s.location,
                    ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
                    :radiusMeters
                  )
              AND (:categoryId IS NULL OR s.category_id = :categoryId)
              AND (:minRating IS NULL OR s.avg_rating >= :minRating)
              AND (:query IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR EXISTS (SELECT 1 FROM shop_services ss2
                              WHERE ss2.shop_id = s.id AND ss2.is_active = TRUE
                                AND LOWER(ss2.name) LIKE LOWER(CONCAT('%', :query, '%'))))
              AND (:maxPrice IS NULL OR EXISTS (
                   SELECT 1 FROM shop_services ss3
                   WHERE ss3.shop_id = s.id AND ss3.is_active = TRUE AND ss3.price <= :maxPrice))
            ORDER BY distanceMeters ASC, s.avg_rating DESC
            LIMIT :limit OFFSET :offset
            """, nativeQuery = true)
    List<NearbyShopProjection> findNearbyApproved(
            @Param("lat") double lat,
            @Param("lng") double lng,
            @Param("radiusMeters") double radiusMeters,
            @Param("categoryId") UUID categoryId,
            @Param("minRating") BigDecimal minRating,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("query") String query,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Query(value = """
            SELECT COUNT(*)
            FROM shops s
            WHERE s.approval_status = 'APPROVED'
              AND s.is_active = TRUE
              AND ST_DWithin(
                    s.location,
                    ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
                    :radiusMeters
                  )
              AND (:categoryId IS NULL OR s.category_id = :categoryId)
              AND (:minRating IS NULL OR s.avg_rating >= :minRating)
              AND (:query IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR EXISTS (SELECT 1 FROM shop_services ss2
                              WHERE ss2.shop_id = s.id AND ss2.is_active = TRUE
                                AND LOWER(ss2.name) LIKE LOWER(CONCAT('%', :query, '%'))))
              AND (:maxPrice IS NULL OR EXISTS (
                   SELECT 1 FROM shop_services ss3
                   WHERE ss3.shop_id = s.id AND ss3.is_active = TRUE AND ss3.price <= :maxPrice))
            """, nativeQuery = true)
    long countNearbyApproved(
            @Param("lat") double lat,
            @Param("lng") double lng,
            @Param("radiusMeters") double radiusMeters,
            @Param("categoryId") UUID categoryId,
            @Param("minRating") BigDecimal minRating,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("query") String query
    );

    /**
     * PostGIS spherical distance discovery query without a radius cutoff, allowing customers
     * to discover and book approved shops outside their nearby range while still seeing
     * exact distance sorted nearest-first.
     */
    @Query(value = """
            SELECT
                s.id                                AS id,
                s.name                              AS name,
                s.description                       AS description,
                c.id                                AS categoryId,
                c.name                              AS categoryName,
                s.address_line                      AS addressLine,
                s.area                              AS area,
                s.city                              AS city,
                s.state                             AS state,
                s.postal_code                       AS postalCode,
                s.latitude                          AS latitude,
                s.longitude                         AS longitude,
                s.avg_rating                        AS avgRating,
                s.review_count                      AS reviewCount,
                ROUND(ST_Distance(
                    s.location,
                    ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography
                ))::int                             AS distanceMeters,
                (SELECT MIN(ss.price) FROM shop_services ss
                 WHERE ss.shop_id = s.id AND ss.is_active = TRUE) AS minPrice
            FROM shops s
            JOIN categories c ON c.id = s.category_id
            WHERE s.approval_status = 'APPROVED'
              AND s.is_active = TRUE
              AND (:categoryId IS NULL OR s.category_id = :categoryId)
              AND (:minRating IS NULL OR s.avg_rating >= :minRating)
              AND (:query IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR EXISTS (SELECT 1 FROM shop_services ss2
                              WHERE ss2.shop_id = s.id AND ss2.is_active = TRUE
                                AND LOWER(ss2.name) LIKE LOWER(CONCAT('%', :query, '%'))))
              AND (:maxPrice IS NULL OR EXISTS (
                   SELECT 1 FROM shop_services ss3
                   WHERE ss3.shop_id = s.id AND ss3.is_active = TRUE AND ss3.price <= :maxPrice))
            ORDER BY distanceMeters ASC, s.avg_rating DESC
            LIMIT :limit OFFSET :offset
            """, nativeQuery = true)
    List<NearbyShopProjection> findApprovedSortedByDistance(
            @Param("lat") double lat,
            @Param("lng") double lng,
            @Param("categoryId") UUID categoryId,
            @Param("minRating") BigDecimal minRating,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("query") String query,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Query(value = """
            SELECT COUNT(*)
            FROM shops s
            WHERE s.approval_status = 'APPROVED'
              AND s.is_active = TRUE
              AND (:categoryId IS NULL OR s.category_id = :categoryId)
              AND (:minRating IS NULL OR s.avg_rating >= :minRating)
              AND (:query IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR EXISTS (SELECT 1 FROM shop_services ss2
                              WHERE ss2.shop_id = s.id AND ss2.is_active = TRUE
                                AND LOWER(ss2.name) LIKE LOWER(CONCAT('%', :query, '%'))))
              AND (:maxPrice IS NULL OR EXISTS (
                   SELECT 1 FROM shop_services ss3
                   WHERE ss3.shop_id = s.id AND ss3.is_active = TRUE AND ss3.price <= :maxPrice))
            """, nativeQuery = true)
    long countApprovedForDistance(
            @Param("categoryId") UUID categoryId,
            @Param("minRating") BigDecimal minRating,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("query") String query
    );

    /**
     * Text/area fallback discovery query used when customer denies location permission.
     */
    @Query(value = """
            SELECT s.*
            FROM shops s
            WHERE s.approval_status = 'APPROVED'
              AND s.is_active = TRUE
              AND (:categoryId IS NULL OR s.category_id = :categoryId)
              AND (:minRating IS NULL OR s.avg_rating >= :minRating)
              AND (:area IS NULL OR LOWER(s.area) LIKE LOWER(CONCAT('%', :area, '%'))
                   OR LOWER(s.city) LIKE LOWER(CONCAT('%', :area, '%'))
                   OR s.postal_code = :area)
              AND (:query IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(s.area) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR EXISTS (SELECT 1 FROM shop_services ss2
                              WHERE ss2.shop_id = s.id AND ss2.is_active = TRUE
                                AND LOWER(ss2.name) LIKE LOWER(CONCAT('%', :query, '%'))))
              AND (:maxPrice IS NULL OR EXISTS (
                   SELECT 1 FROM shop_services ss3
                   WHERE ss3.shop_id = s.id AND ss3.is_active = TRUE AND ss3.price <= :maxPrice))
            ORDER BY s.avg_rating DESC, s.review_count DESC, s.name ASC
            """,
            countQuery = """
            SELECT COUNT(*)
            FROM shops s
            WHERE s.approval_status = 'APPROVED'
              AND s.is_active = TRUE
              AND (:categoryId IS NULL OR s.category_id = :categoryId)
              AND (:minRating IS NULL OR s.avg_rating >= :minRating)
              AND (:area IS NULL OR LOWER(s.area) LIKE LOWER(CONCAT('%', :area, '%'))
                   OR LOWER(s.city) LIKE LOWER(CONCAT('%', :area, '%'))
                   OR s.postal_code = :area)
              AND (:query IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(s.area) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR EXISTS (SELECT 1 FROM shop_services ss2
                              WHERE ss2.shop_id = s.id AND ss2.is_active = TRUE
                                AND LOWER(ss2.name) LIKE LOWER(CONCAT('%', :query, '%'))))
              AND (:maxPrice IS NULL OR EXISTS (
                   SELECT 1 FROM shop_services ss3
                   WHERE ss3.shop_id = s.id AND ss3.is_active = TRUE AND ss3.price <= :maxPrice))
            """,
            nativeQuery = true)
    Page<Shop> searchApprovedFallback(
            @Param("categoryId") UUID categoryId,
            @Param("minRating") BigDecimal minRating,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("area") String area,
            @Param("query") String query,
            Pageable pageable
    );
}
