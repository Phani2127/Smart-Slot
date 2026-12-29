package com.smartslot.review.controller;

import com.smartslot.review.dto.OwnerReplyRequest;
import com.smartslot.review.dto.ReviewResponse;
import com.smartslot.review.service.ReviewService;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/owner/reviews")
@Tag(name = "Owner Reviews", description = "Respond to customer reviews")
public class OwnerReviewController {

    private final ReviewService reviewService;

    public OwnerReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PutMapping("/{id}/reply")
    @Operation(summary = "Reply to a customer review on an owned shop")
    public ReviewResponse reply(@AuthenticationPrincipal UserPrincipal principal,
                                @PathVariable UUID id,
                                @Valid @RequestBody OwnerReplyRequest request) {
        return reviewService.replyToReview(principal, id, request);
    }
}
