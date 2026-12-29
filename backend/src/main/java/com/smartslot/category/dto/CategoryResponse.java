package com.smartslot.category.dto;

import java.util.UUID;

public record CategoryResponse(
        UUID id,
        String name,
        String slug,
        String description,
        String iconUrl,
        boolean active
) {
}
