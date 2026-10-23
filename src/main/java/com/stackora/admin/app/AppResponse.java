package com.stackora.admin.app;

import java.time.Instant;
import java.util.List;

public record AppResponse(
        String appId,
        String name,
        String description,
        String url,
        IntegrationType integrationType,
        FederationConfig federation,
        boolean active,
        List<AccessFlag> accessFlags,
        /** Relative URL of the stored icon (versioned for cache busting), or null when none is uploaded. */
        String iconUrl,
        Instant createdAt,
        Instant updatedAt) {

    public static AppResponse from(AppDocument app) {
        return new AppResponse(app.getAppId(), app.getName(), app.getDescription(), app.getUrl(),
                app.getIntegrationType(), app.getFederation(), app.isActive(), List.copyOf(app.getAccessFlags()),
                iconUrl(app), app.getCreatedAt(), app.getUpdatedAt());
    }

    public static String iconUrl(AppDocument app) {
        if (app.getIcon() == null) {
            return null;
        }
        long version = app.getUpdatedAt() == null ? 0 : app.getUpdatedAt().toEpochMilli();
        return "/api/apps/" + app.getAppId() + "/icon?v=" + version;
    }
}
