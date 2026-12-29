package com.smartslot.favourite.dto;

import java.util.UUID;

public record FavouriteStatusResponse(
        UUID shopId,
        boolean favourited
) {
}
