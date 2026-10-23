package com.stackora.admin.access;

import java.util.List;

import com.stackora.admin.app.AccessFlag;
import com.stackora.admin.app.FederationConfig;
import com.stackora.admin.app.IntegrationType;

/** An app the user may open, with the flags the user effectively holds on it. */
public record AccessibleApp(
        String appId,
        String name,
        String description,
        String iconUrl,
        String url,
        IntegrationType integrationType,
        FederationConfig federation,
        List<AccessFlag> accessFlags,
        /** Roles of the user that grant this app. */
        List<String> grantedVia) {

    public List<String> flagCodes() {
        return accessFlags.stream().map(AccessFlag::code).toList();
    }
}
