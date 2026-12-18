package com.paylink.notifications.infrastructure;

import com.paylink.notifications.domain.NotificationService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Wakes up regularly and asks the service to retry messages that failed earlier. */
@Component
public class NotificationRetryScheduler {

    private final NotificationService service;

    public NotificationRetryScheduler(NotificationService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${paylink.notifications.poll-interval-ms:30000}")
    public void retryFailed() {
        service.retryFailed();
    }
}
