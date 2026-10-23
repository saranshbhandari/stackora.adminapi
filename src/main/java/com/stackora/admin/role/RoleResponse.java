package com.stackora.admin.role;

import java.time.Instant;
import java.util.List;

public record RoleResponse(
        String roleId,
        String roleName,
        String description,
        boolean active,
        List<AppAccessGrant> appAccess,
        Instant createdAt,
        Instant updatedAt) {

    public static RoleResponse from(RoleDocument role) {
        return new RoleResponse(role.getRoleId(), role.getRoleName(), role.getDescription(), role.isActive(),
                List.copyOf(role.getAppAccess()), role.getCreatedAt(), role.getUpdatedAt());
    }
}
