package com.stackora.admin.role;

import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.NotBlank;

/**
 * Grants access to one app. With {@code allFeatures} every flag the app defines (now or later) is granted and
 * {@code flags} is ignored; otherwise only the listed flag codes are granted.
 */
public record AppAccessGrant(
        @NotBlank String appId,
        boolean allFeatures,
        List<@NotBlank String> flags) {

    public AppAccessGrant {
        flags = flags == null || allFeatures ? List.of() : List.copyOf(flags);
    }

    public AppAccessGrant withoutFlags(Set<String> removed) {
        return new AppAccessGrant(appId, allFeatures, flags.stream().filter(f -> !removed.contains(f)).toList());
    }

    public static AppAccessGrant all(String appId) {
        return new AppAccessGrant(appId, true, List.of());
    }

    public static AppAccessGrant selected(String appId, List<String> flags) {
        return new AppAccessGrant(appId, false, flags);
    }
}
