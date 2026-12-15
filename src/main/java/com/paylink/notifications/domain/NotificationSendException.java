package com.paylink.notifications.domain;

/** A provider (SMS, email or push) could not deliver a message. */
public class NotificationSendException extends Exception {

    private static final long serialVersionUID = 1L;

    public NotificationSendException(String message) {
        super(message);
    }

    public NotificationSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
