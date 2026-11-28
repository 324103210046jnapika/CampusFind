package com.campusfind.exception;

/**
 * Exception thrown when automated notification email dispatch fails
 * due to missing recipient, invalid report state, or SMTP delivery errors.
 */
public class EmailDeliveryException extends RuntimeException {

    public EmailDeliveryException(String message) {
        super(message);
    }

    public EmailDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
