package com.smartslot.receipt.repository;

import com.smartslot.receipt.entity.ReceiptItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ReceiptItemRepository extends JpaRepository<ReceiptItem, UUID> {

    List<ReceiptItem> findByReceiptIdOrderBySortOrderAsc(UUID receiptId);

    @Modifying
    @Query("DELETE FROM ReceiptItem i WHERE i.receipt.id = :receiptId AND i.itemType = 'CHARGE'")
    void deleteChargesByReceiptId(@Param("receiptId") UUID receiptId);
}
