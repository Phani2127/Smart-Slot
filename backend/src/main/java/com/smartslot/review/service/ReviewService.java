package com.smartslot.review.service;

import com.smartslot.appointment.entity.Appointment;
import com.smartslot.appointment.entity.AppointmentStatus;
import com.smartslot.appointment.service.AppointmentService;
import com.smartslot.common.dto.PageResponse;
import com.smartslot.exception.BadRequestException;
import com.smartslot.exception.ConflictException;
import com.smartslot.exception.ForbiddenException;
import com.smartslot.exception.ResourceNotFoundException;
import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationService;
import com.smartslot.review.dto.CreateReviewRequest;
import com.smartslot.review.dto.OwnerReplyRequest;
import com.smartslot.review.dto.ReviewResponse;
import com.smartslot.review.entity.Review;
import com.smartslot.review.repository.ReviewRepository;
import com.smartslot.security.OwnershipValidator;
import com.smartslot.security.UserPrincipal;
import com.smartslot.shop.service.ShopService;
import com.smartslot.user.entity.User;
import com.smartslot.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final AppointmentService appointmentService;
    private final ShopService shopService;
    private final UserService userService;
    private final NotificationService notificationService;
    private final OwnershipValidator ownershipValidator;
    private final Clock clock;

    public ReviewService(ReviewRepository reviewRepository,
                         AppointmentService appointmentService,
                         ShopService shopService,
                         UserService userService,
                         NotificationService notificationService,
                         OwnershipValidator ownershipValidator,
                         Clock clock) {
        this.reviewRepository = reviewRepository;
        this.appointmentService = appointmentService;
        this.shopService = shopService;
        this.userService = userService;
        this.notificationService = notificationService;
        this.ownershipValidator = ownershipValidator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> listPublicReviews(UUID shopId, Pageable pageable) {
        shopService.requirePublicShop(shopId);
        Page<ReviewResponse> page = reviewRepository
                .findByShopIdAndVisibleTrueOrderByCreatedAtDesc(shopId, pageable)
                .map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public ReviewResponse createReview(UserPrincipal customerPrincipal, CreateReviewRequest req) {
        Appointment appt = appointmentService.findByIdOrThrow(req.appointmentId());
        if (appt.getCustomer() == null || !appt.getCustomer().getId().equals(customerPrincipal.getId())) {
            throw new ForbiddenException("You can only review your own appointments");
        }
        if (appt.getStatus() != AppointmentStatus.COMPLETED) {
            throw new BadRequestException("Only completed appointments can be reviewed");
        }
        if (reviewRepository.existsByAppointmentId(appt.getId())) {
            throw new ConflictException("A review has already been submitted for this appointment");
        }

        User customer = userService.findByIdOrThrow(customerPrincipal.getId());
        String comment = req.comment() == null || req.comment().isBlank() ? null : req.comment().trim();
        Review review = reviewRepository.save(new Review(appt, appt.getShop(), customer, req.rating(), comment));

        notificationService.notifyUser(
                appt.getShop().getOwner(),
                NotificationType.REVIEW_RECEIVED,
                "New Review Received",
                customer.getFullName() + " rated " + appt.getShop().getName() + " " + req.rating() + "/5.",
                "REVIEW",
                review.getId()
        );
        return toResponse(review);
    }

    @Transactional
    public ReviewResponse replyToReview(UserPrincipal ownerPrincipal, UUID reviewId, OwnerReplyRequest req) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found"));
        ownershipValidator.requireOwnerOrAdmin(ownerPrincipal, review.getShop().getOwner().getId(), "review");
        review.setOwnerReply(req.reply().trim());
        review.setOwnerRepliedAt(Instant.now(clock));
        return toResponse(reviewRepository.save(review));
    }

    private ReviewResponse toResponse(Review r) {
        return new ReviewResponse(
                r.getId(),
                r.getAppointment().getId(),
                r.getShop().getId(),
                r.getCustomer().getId(),
                r.getCustomer().getFullName(),
                r.getRating(),
                r.getComment(),
                r.getOwnerReply(),
                r.getOwnerRepliedAt(),
                r.getCreatedAt()
        );
    }
}
