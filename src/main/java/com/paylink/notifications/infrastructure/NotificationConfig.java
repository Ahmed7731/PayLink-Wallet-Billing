package com.paylink.notifications.infrastructure;

import com.paylink.notifications.domain.Channel;
import com.paylink.notifications.domain.NotificationRepository;
import com.paylink.notifications.domain.NotificationSender;
import com.paylink.notifications.domain.NotificationService;
import com.paylink.notifications.domain.NotificationTemplates;
import com.paylink.notifications.domain.PaymentEventPublisher;
import com.paylink.notifications.domain.RetryPolicy;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Wires the Notifications module. Payment events arrive from RabbitMQ through
 * {@link NotificationRabbitListener} and are dispatched to observers via
 * {@link PaymentEventPublisher}.
 */
@Configuration
@EnableScheduling
public class NotificationConfig {

    @Bean
    public NotificationRepository notificationRepository() {
        return new InMemoryNotificationRepository();
    }

    @Bean
    public RetryPolicy notificationRetryPolicy(
            @Value("${paylink.notifications.max-retries:3}") int maxRetries,
            @Value("${paylink.notifications.retry-delay:PT1M}") String retryDelay) {
        return new RetryPolicy(maxRetries, Duration.parse(retryDelay));
    }

    @Bean
    public PaymentEventPublisher notificationEventPublisher() {
        return new PaymentEventPublisher();
    }

    @Bean
    public NotificationService notificationService(
            NotificationRepository repository,
            RetryPolicy retryPolicy,
            PaymentEventPublisher publisher) {
        Map<Channel, NotificationSender> senders = Map.of(
                Channel.SMS, new MockNotificationSender(),
                Channel.EMAIL, new MockNotificationSender(),
                Channel.PUSH, new MockNotificationSender());
        NotificationService service = new NotificationService(
                repository, senders, NotificationTemplates.defaults(), Clock.systemUTC(), retryPolicy);
        publisher.subscribe(service);
        return service;
    }

    @Bean
    public NotificationRabbitListener notificationRabbitListener(PaymentEventPublisher publisher) {
        return new NotificationRabbitListener(publisher);
    }
}
