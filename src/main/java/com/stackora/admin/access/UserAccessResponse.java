package com.stackora.admin.access;

import java.util.List;

public record UserAccessResponse(
        String userId,
        String userName,
        String email,
        boolean active,
        RoleSummary primaryRole,
        List<RoleSummary> roles,
        List<AccessibleApp> apps) {
}
