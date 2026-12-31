package com.smartslot.receipt.repository;

import com.smartslot.receipt.entity.ReceiptPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReceiptPaymentRepository extends JpaRepository<ReceiptPayment, UUID> {

    List<ReceiptPayment> findByReceiptIdOrderByPaidAtDesc(UUID receiptId);
}
