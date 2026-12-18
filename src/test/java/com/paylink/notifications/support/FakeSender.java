package com.paylink.notifications.support;

import com.paylink.notifications.domain.Channel;
import com.paylink.notifications.domain.NotificationSendException;
import com.paylink.notifications.domain.NotificationSender;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A provider for tests: records what it delivered and can be told to fail. */
public class FakeSender implements NotificationSender {

    private final List<String> delivered = new ArrayList<>();
    private int calls;
    private boolean down;
    private int failuresLeft;

    public void setDown(boolean down) {
        this.down = down;
    }

    /** Fail the next {@code count} calls, then work again. */
    public void failNext(int count) {
        this.failuresLeft = count;
    }

    public List<String> delivered() {
        return delivered;
    }

    public int calls() {
        return calls;
    }

    @Override
    public void send(UUID accountId, Channel channel, String message)
            throws NotificationSendException {
        calls++;
        if (down) {
            throw new NotificationSendException("provider down");
        }
        if (failuresLeft > 0) {
            failuresLeft--;
            throw new NotificationSendException("temporary failure");
        }
        delivered.add(message);
    }
}
