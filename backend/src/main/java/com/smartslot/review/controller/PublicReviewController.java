package com.smartslot.review.controller;

import com.smartslot.common.dto.PageResponse;
import com.smartslot.review.dto.ReviewResponse;
import com.smartslot.review.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/shops")
@Tag(name = "Public Reviews", description = "View verified customer reviews for approved shops")
public class PublicReviewController {

    private final ReviewService reviewService;

    public PublicReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/{id}/reviews")
    @Operation(summary = "List visible reviews for an approved shop")
    public PageResponse<ReviewResponse> listByShop(@PathVariable UUID id,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return reviewService.listPublicReviews(id, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }
}
