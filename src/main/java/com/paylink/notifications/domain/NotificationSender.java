package com.paylink.notifications.domain;

import java.util.UUID;

/** Port to one external provider. Real providers are out of scope: mocks implement it. */
public interface NotificationSender {

    void send(UUID accountId, Channel channel, String message) throws NotificationSendException;
}
