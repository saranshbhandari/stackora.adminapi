package com.stackora.admin.common;

public class NotFoundException extends RuntimeException {

    public NotFoundException(String entity, String id) {
        super(entity + " '" + id + "' was not found");
    }
}
