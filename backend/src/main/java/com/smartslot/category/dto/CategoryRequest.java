package com.smartslot.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @NotBlank(message = "Category name is required")
        @Size(max = 80, message = "Name must not exceed 80 characters")
        String name,

        @Size(max = 100, message = "Slug must not exceed 100 characters")
        String slug,

        @Size(max = 500, message = "Description must not exceed 500 characters")
        String description,

        @Size(max = 512, message = "Icon URL must not exceed 512 characters")
        String iconUrl,

        Boolean active
) {
}
