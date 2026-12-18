package com.paylink.notifications.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Message text for one channel and one kind of payment result. */
public record NotificationTemplate(
        String code, Channel channel, PaymentEventType eventType, String body) {

    public NotificationTemplate {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(body, "body");
    }

    /** Fills {amount}, {total} and {reason} in the body from the event. */
    public String render(PaymentEvent event) {
        return body.replace("{amount}", money(event.billAmount()))
                .replace("{total}", money(event.totalAmount()))
                .replace("{reason}", event.reason() == null ? "" : event.reason());
    }

    private static String money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
