package com.stackora.admin.user;

import java.time.Instant;
import java.util.List;

public record UserResponse(
        String userId,
        String userName,
        String email,
        boolean active,
        List<String> roleIds,
        String primaryRoleId,
        Instant createdAt,
        Instant updatedAt) {

    public static UserResponse from(UserDocument user) {
        return new UserResponse(user.getUserId(), user.getUserName(), user.getEmail(), user.isActive(),
                List.copyOf(user.getRoleIds()), user.getPrimaryRoleId(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
