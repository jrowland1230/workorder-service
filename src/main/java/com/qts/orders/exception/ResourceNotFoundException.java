package com.qts.orders.exception;

/** Signals that a requested domain resource does not exist. */
public class ResourceNotFoundException extends RuntimeException {
    /** Creates a not-found error with a safe API message. */
    public ResourceNotFoundException(String message) { super(message); }
}
