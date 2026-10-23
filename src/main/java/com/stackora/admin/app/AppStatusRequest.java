package com.stackora.admin.app;

import jakarta.validation.constraints.NotNull;

public record AppStatusRequest(@NotNull Boolean active) {
}
