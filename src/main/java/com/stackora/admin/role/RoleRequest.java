package com.stackora.admin.role;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Create/update payload. {@code roleId} is ignored on update (the path id wins). */
public record RoleRequest(
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "must not contain spaces; use letters, digits, _ or -")
        String roleId,
        @NotBlank @Size(max = 128) String roleName,
        @Size(max = 1024) String description,
        boolean active,
        List<@NotNull @Valid AppAccessGrant> appAccess) {

    public List<AppAccessGrant> appAccessOrEmpty() {
        return appAccess == null ? List.of() : appAccess;
    }
}
