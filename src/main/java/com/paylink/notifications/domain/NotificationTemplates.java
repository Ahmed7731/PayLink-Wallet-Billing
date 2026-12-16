package com.paylink.notifications.domain;

import java.util.List;
import java.util.Optional;

/** The set of message templates the system knows. */
public class NotificationTemplates {

    private final List<NotificationTemplate> templates;

    public NotificationTemplates(List<NotificationTemplate> templates) {
        this.templates = List.copyOf(templates);
    }

    /** Default texts for SMS, push and email (FR-22). */
    public static NotificationTemplates defaults() {
        return new NotificationTemplates(List.of(
                new NotificationTemplate("SMS_COMPLETED", Channel.SMS, PaymentEventType.COMPLETED,
                        "PayLink: your payment of {amount} EGP is complete. Total charged: {total} EGP."),
                new NotificationTemplate("PUSH_COMPLETED", Channel.PUSH, PaymentEventType.COMPLETED,
                        "Payment completed: {amount} EGP (total {total} EGP)."),
                new NotificationTemplate("SMS_FAILED", Channel.SMS, PaymentEventType.FAILED,
                        "PayLink: your payment of {amount} EGP failed. Reason: {reason}"),
                new NotificationTemplate("PUSH_FAILED", Channel.PUSH, PaymentEventType.FAILED,
                        "Payment failed: {amount} EGP. Reason: {reason}"),
                new NotificationTemplate("EMAIL_COMPLETED", Channel.EMAIL, PaymentEventType.COMPLETED,
                        "PayLink payment confirmation: your payment of {amount} EGP is complete. "
                                + "Total charged: {total} EGP."),
                new NotificationTemplate("EMAIL_FAILED", Channel.EMAIL, PaymentEventType.FAILED,
                        "PayLink payment failed: your payment of {amount} EGP did not go through. "
                                + "Reason: {reason}")));
    }

    public Optional<NotificationTemplate> find(Channel channel, PaymentEventType type) {
        return templates.stream()
                .filter(t -> t.channel() == channel && t.eventType() == type)
                .findFirst();
    }
}
