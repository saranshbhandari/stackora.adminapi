package com.stackora.admin.session;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Dev session settings. The token is an HS256 JWT signed with {@code tokenSecret}; it is a stand-in until a real
 * identity provider is wired in.
 */
@ConfigurationProperties("stackora.session")
public record SessionProperties(String issuer, String tokenSecret, Duration tokenTtl) {

    public SessionProperties {
        issuer = issuer == null ? "stackora-admin" : issuer;
        tokenTtl = tokenTtl == null ? Duration.ofHours(8) : tokenTtl;
        if (tokenSecret == null || tokenSecret.length() < 32) {
            throw new IllegalArgumentException("stackora.session.token-secret must be at least 32 characters");
        }
    }
}
