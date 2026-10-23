package com.stackora.admin.access;

import com.stackora.admin.role.RoleDocument;

public record RoleSummary(String roleId, String roleName, boolean active) {

    static RoleSummary from(RoleDocument role) {
        return new RoleSummary(role.getRoleId(), role.getRoleName(), role.isActive());
    }
}
