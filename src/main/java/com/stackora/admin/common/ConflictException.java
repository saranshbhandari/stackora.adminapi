package com.stackora.admin.common;

/** Duplicate ids or operations blocked by references from other entities. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
