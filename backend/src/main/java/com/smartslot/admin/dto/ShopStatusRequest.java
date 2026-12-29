package com.smartslot.admin.dto;

import jakarta.validation.constraints.NotNull;

public record ShopStatusRequest(
        @NotNull(message = "Active flag is required")
        Boolean active
) {
}
