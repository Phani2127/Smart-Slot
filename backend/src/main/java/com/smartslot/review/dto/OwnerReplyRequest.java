package com.smartslot.review.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OwnerReplyRequest(
        @NotBlank(message = "Reply cannot be blank")
        @Size(max = 2000)
        String reply
) {
}
