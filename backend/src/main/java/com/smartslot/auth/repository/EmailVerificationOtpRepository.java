package com.smartslot.auth.repository;

import com.smartslot.auth.entity.EmailVerificationOtp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface EmailVerificationOtpRepository extends JpaRepository<EmailVerificationOtp, UUID> {

    Optional<EmailVerificationOtp> findTopByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<EmailVerificationOtp> findTopByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(UUID userId);

    @Modifying
    @Query("UPDATE EmailVerificationOtp o SET o.usedAt = :now WHERE o.user.id = :userId AND o.usedAt IS NULL")
    int invalidateAllActiveByUserId(@Param("userId") UUID userId, @Param("now") Instant now);
}
