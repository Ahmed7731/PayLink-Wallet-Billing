package com.paylink.notifications.infrastructure;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.notifications.domain.Channel;
import com.paylink.notifications.domain.NotificationSendException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MockNotificationSenderTest {

    @Test
    void sendAndOutageBehaviour() {
        MockNotificationSender sender = new MockNotificationSender();

        assertDoesNotThrow(() -> sender.send(UUID.randomUUID(), Channel.SMS, "hello"));

        sender.setDown(true);
        assertThrows(NotificationSendException.class,
                () -> sender.send(UUID.randomUUID(), Channel.SMS, "hello"));
    }
}