package com.shopkart.api.exception;

/**
 * Mapped to 422 Unprocessable Entity: the request is well-formed but breaks a business rule,
 * e.g. not enough stock, or an invalid order status change.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
