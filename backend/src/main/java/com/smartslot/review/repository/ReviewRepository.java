package com.smartslot.review.repository;

import com.smartslot.review.entity.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    boolean existsByAppointmentId(UUID appointmentId);

    Page<Review> findByShopIdAndVisibleTrueOrderByCreatedAtDesc(UUID shopId, Pageable pageable);
}
