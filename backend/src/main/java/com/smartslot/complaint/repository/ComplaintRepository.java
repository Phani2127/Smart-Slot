package com.smartslot.complaint.repository;

import com.smartslot.complaint.entity.Complaint;
import com.smartslot.complaint.entity.ComplaintStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface ComplaintRepository extends JpaRepository<Complaint, UUID> {

    @Query("""
            SELECT c FROM Complaint c
            WHERE (:status IS NULL OR c.status = :status)
            ORDER BY c.createdAt DESC
            """)
    Page<Complaint> findByOptionalStatus(@Param("status") ComplaintStatus status, Pageable pageable);

    long countByStatus(ComplaintStatus status);

    long countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(ComplaintStatus status, Instant start, Instant end);
}
