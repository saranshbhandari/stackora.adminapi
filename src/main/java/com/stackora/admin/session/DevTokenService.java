package com.stackora.admin.session;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Service;

import com.stackora.admin.access.AccessibleApp;
import com.stackora.admin.access.RoleSummary;
import com.stackora.admin.access.UserAccessResponse;

import tools.jackson.databind.json.JsonMapper;

/** Issues HS256-signed JWTs describing the user and the flags they hold per app. */
@Service
public class DevTokenService {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    private final SessionProperties properties;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public DevTokenService(SessionProperties properties, JsonMapper jsonMapper, Clock clock) {
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public IssuedToken issue(UserAccessResponse access) {
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(properties.tokenTtl());

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", properties.issuer());
        claims.put("sub", access.userId());
        claims.put("name", access.userName());
        claims.put("roles", access.roles().stream().map(RoleSummary::roleId).toList());
        claims.put("primaryRole", access.primaryRole() == null ? null : access.primaryRole().roleId());
        Map<String, Object> appFlags = new LinkedHashMap<>();
        for (AccessibleApp app : access.apps()) {
            appFlags.put(app.appId(), app.flagCodes());
        }
        claims.put("apps", appFlags);
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", expiresAt.getEpochSecond());

        String header = encode(Map.of("alg", "HS256", "typ", "JWT"));
        String payload = encode(claims);
        String signingInput = header + "." + payload;
        return new IssuedToken(signingInput + "." + sign(signingInput), expiresAt);
    }

    private String encode(Map<String, ?> json) {
        return B64.encodeToString(jsonMapper.writeValueAsBytes(json));
    }

    private String sign(String input) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.tokenSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return B64.encodeToString(mac.doFinal(input.getBytes(StandardCharsets.US_ASCII)));
        }
        catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to sign token", ex);
        }
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }
}
