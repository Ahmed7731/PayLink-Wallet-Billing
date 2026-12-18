package com.paylink.notifications.infrastructure;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.notifications.domain.NotificationService;
import org.junit.jupiter.api.Test;

class NotificationRetrySchedulerTest {

    @Test
    void retryFailedDelegatesToService() {
        NotificationService service = mock(NotificationService.class);
        new NotificationRetryScheduler(service).retryFailed();
        verify(service).retryFailed();
    }
}