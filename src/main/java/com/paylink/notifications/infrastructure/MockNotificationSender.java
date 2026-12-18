package com.paylink.notifications.infrastructure;

import com.paylink.notifications.domain.Channel;
import com.paylink.notifications.domain.NotificationSendException;
import com.paylink.notifications.domain.NotificationSender;
import java.util.UUID;
import java.util.logging.Logger;

/** A mock provider that logs messages and can be switched off to simulate an outage. */
public class MockNotificationSender implements NotificationSender {

    private static final Logger LOG = Logger.getLogger(MockNotificationSender.class.getName());

    private volatile boolean down;

    public void setDown(boolean down) {
        this.down = down;
    }

    @Override
    public void send(UUID accountId, Channel channel, String message)
            throws NotificationSendException {
        if (down) {
            throw new NotificationSendException(channel + " provider is down");
        }
        LOG.info(channel + " to account " + accountId + ": " + message);
    }
}
