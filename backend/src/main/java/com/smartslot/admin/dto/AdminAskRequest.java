package com.smartslot.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminAskRequest(
        @NotBlank(message = "Please enter a question.")
        @Size(max = 500, message = "Question must be 500 characters or fewer.")
        String question
) {
}
