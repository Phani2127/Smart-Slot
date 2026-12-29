package com.smartslot.security;

import com.smartslot.exception.ForbiddenException;
import com.smartslot.user.entity.Role;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OwnershipValidatorTest {

    private final OwnershipValidator validator = new OwnershipValidator();

    @Test
    void allowsResourceOwner() {
        UUID ownerId = UUID.randomUUID();
        UserPrincipal owner = new UserPrincipal(ownerId, "owner@test.com", "hash", Role.SHOP_OWNER, false, true);
        assertDoesNotThrow(() -> validator.requireOwnerOrAdmin(owner, ownerId, "shop"));
    }

    @Test
    void allowsAdminForAnyResource() {
        UserPrincipal admin = new UserPrincipal(UUID.randomUUID(), "admin@test.com", "hash", Role.ADMIN, false, true);
        assertDoesNotThrow(() -> validator.requireOwnerOrAdmin(admin, UUID.randomUUID(), "shop"));
    }

    @Test
    void deniesDifferentOwner() {
        UserPrincipal otherOwner = new UserPrincipal(UUID.randomUUID(), "other@test.com", "hash", Role.SHOP_OWNER, false, true);
        assertThrows(ForbiddenException.class,
                () -> validator.requireOwnerOrAdmin(otherOwner, UUID.randomUUID(), "shop"));
    }
}
