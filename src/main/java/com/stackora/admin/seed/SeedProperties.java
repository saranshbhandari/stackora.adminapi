package com.stackora.admin.seed;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("stackora.seed")
public record SeedProperties(boolean enabled, String demoAppUrl) {
}
