package com.qts.orders.exception;

/** Signals an invalid lifecycle action or conflicting business state. */
public class BusinessConflictException extends RuntimeException {
    /** Creates a conflict error with a safe API message. */
    public BusinessConflictException(String message) { super(message); }
}
