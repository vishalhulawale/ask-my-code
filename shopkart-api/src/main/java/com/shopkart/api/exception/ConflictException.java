package com.shopkart.api.exception;

/** Mapped to 409 Conflict, e.g. a duplicate SKU or username. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
