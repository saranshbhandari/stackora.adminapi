package com.stackora.admin.app;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Create/update payload. {@code appId} is ignored on update (the path id wins). */
public record AppRequest(
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "^[a-z0-9][a-z0-9-]*$", message = "must be lowercase letters, digits and dashes")
        String appId,
        @NotBlank @Size(max = 128) String name,
        @Size(max = 1024) String description,
        @NotBlank @Size(max = 2048)
        @Pattern(regexp = "^(https?://|/).*", message = "must be an absolute http(s) URL or a path starting with /")
        String url,
        @NotNull IntegrationType integrationType,
        @Valid FederationConfig federation,
        boolean active,
        @Valid List<@NotNull @Valid AccessFlag> accessFlags) {

    public List<AccessFlag> accessFlagsOrEmpty() {
        return accessFlags == null ? List.of() : accessFlags;
    }
}
