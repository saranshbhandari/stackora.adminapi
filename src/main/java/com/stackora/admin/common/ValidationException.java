package com.stackora.admin.common;

/** Business-rule validation failure (beyond bean validation), reported as 400. */
public class ValidationException extends RuntimeException {

    public ValidationException(String message) {
        super(message);
    }
}
