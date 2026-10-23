package com.stackora.admin.user;

import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Create/update payload. {@code userId} is ignored on update (the path id wins). */
public record UserRequest(
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "^[A-Za-z0-9._@-]+$", message = "must not contain spaces; use letters, digits, . _ @ or -")
        String userId,
        @NotBlank @Size(max = 128) String userName,
        @Email @Size(max = 256) String email,
        boolean active,
        List<@NotBlank String> roleIds,
        String primaryRoleId) {

    public List<String> roleIdsOrEmpty() {
        return roleIds == null ? List.of() : roleIds.stream().distinct().toList();
    }
}
