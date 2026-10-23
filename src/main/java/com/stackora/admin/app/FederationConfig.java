package com.stackora.admin.app;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Which module the host loads from a Native Federation remote and which exported component it renders.
 * Example: exposedModule {@code ./Component}, componentName {@code AppComponent}.
 */
public record FederationConfig(
        @NotBlank @Size(max = 128) String exposedModule,
        @NotBlank @Size(max = 128) String componentName) {
}
