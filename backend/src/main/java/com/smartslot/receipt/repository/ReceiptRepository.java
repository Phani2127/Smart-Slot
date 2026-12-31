package com.smartslot.receipt.repository;

import com.smartslot.receipt.entity.PaymentStatus;
import com.smartslot.receipt.entity.Receipt;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReceiptRepository extends JpaRepository<Receipt, UUID> {

    Optional<Receipt> findByAppointmentId(UUID appointmentId);

    Optional<Receipt> findByShareToken(String shareToken);

    boolean existsByReceiptNumber(String receiptNumber);

    List<Receipt> findByAppointmentIdIn(Collection<UUID> appointmentIds);

    Page<Receipt> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    @Query("""
            SELECT r FROM Receipt r
            WHERE r.shop.id = :shopId
              AND (:status IS NULL OR r.paymentStatus = :status)
              AND COALESCE(r.issuedAt, r.createdAt) >= :start
              AND COALESCE(r.issuedAt, r.createdAt) < :end
              AND (
                  LOWER(r.receiptNumber) LIKE :pattern
                  OR LOWER(r.customerName) LIKE :pattern
                  OR LOWER(r.appointment.bookingReference) LIKE :pattern
              )
            ORDER BY COALESCE(r.issuedAt, r.createdAt) DESC
            """)
    Page<Receipt> searchByShop(@Param("shopId") UUID shopId,
                               @Param("status") PaymentStatus status,
                               @Param("start") Instant start,
                               @Param("end") Instant end,
                               @Param("pattern") String pattern,
                               Pageable pageable);

    @Query("""
            SELECT r FROM Receipt r
            WHERE r.shop.id = :shopId
              AND (:status IS NULL OR r.paymentStatus = :status)
              AND COALESCE(r.issuedAt, r.createdAt) >= :start
              AND COALESCE(r.issuedAt, r.createdAt) < :end
            ORDER BY COALESCE(r.issuedAt, r.createdAt) DESC
            """)
    Page<Receipt> findByShopAndOptionalStatus(@Param("shopId") UUID shopId,
                                              @Param("status") PaymentStatus status,
                                              @Param("start") Instant start,
                                              @Param("end") Instant end,
                                              Pageable pageable);

    @Query("""
            SELECT COALESCE(SUM(r.totalAmount), 0) FROM Receipt r
            WHERE r.shop.id = :shopId
              AND r.paymentStatus <> 'PENDING_BILL'
              AND COALESCE(r.issuedAt, r.createdAt) >= :start
              AND COALESCE(r.issuedAt, r.createdAt) < :end
            """)
    BigDecimal sumTotalBilledByShop(@Param("shopId") UUID shopId,
                                    @Param("start") Instant start,
                                    @Param("end") Instant end);

    @Query("""
            SELECT COALESCE(SUM(r.amountPaid), 0) FROM Receipt r
            WHERE r.shop.id = :shopId
              AND r.paymentStatus <> 'PENDING_BILL'
              AND COALESCE(r.issuedAt, r.createdAt) >= :start
              AND COALESCE(r.issuedAt, r.createdAt) < :end
            """)
    BigDecimal sumCollectedByShop(@Param("shopId") UUID shopId,
                                  @Param("start") Instant start,
                                  @Param("end") Instant end);

    @Query("""
            SELECT COALESCE(SUM(r.balanceDue), 0) FROM Receipt r
            WHERE r.shop.id = :shopId
              AND r.paymentStatus IN ('UNPAID', 'PARTIALLY_PAID')
              AND COALESCE(r.issuedAt, r.createdAt) >= :start
              AND COALESCE(r.issuedAt, r.createdAt) < :end
            """)
    BigDecimal sumPendingBalanceByShop(@Param("shopId") UUID shopId,
                                       @Param("start") Instant start,
                                       @Param("end") Instant end);

    @Query("""
            SELECT COUNT(r) FROM Receipt r
            WHERE r.shop.id = :shopId
              AND r.paymentStatus = 'PENDING_BILL'
              AND COALESCE(r.issuedAt, r.createdAt) >= :start
              AND COALESCE(r.issuedAt, r.createdAt) < :end
            """)
    long countPendingBillsByShop(@Param("shopId") UUID shopId,
                                 @Param("start") Instant start,
                                 @Param("end") Instant end);
}
