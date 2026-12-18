package com.paylink.notifications.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import com.paylink.notifications.domain.NotificationRepository;
import com.paylink.notifications.domain.NotificationService;
import com.paylink.notifications.domain.PaymentEventPublisher;
import com.paylink.notifications.domain.RetryPolicy;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class NotificationConfigTest {

    private final NotificationConfig config = new NotificationConfig();

    @Test
    void beansAreWired() {
        NotificationRepository repository = config.notificationRepository(mock(JdbcTemplate.class));
        assertInstanceOf(JdbcNotificationRepository.class, repository);

        RetryPolicy policy = config.notificationRetryPolicy(3, "PT1M");
        assertEquals(3, policy.maxRetries());

        PaymentEventPublisher publisher = config.notificationEventPublisher();
        assertNotNull(publisher);

        NotificationService service = config.notificationService(
                repository, policy, publisher, Clock.systemUTC());
        assertNotNull(service);
    }
}