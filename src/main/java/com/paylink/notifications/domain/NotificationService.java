package com.paylink.notifications.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Observer of payment results. Builds one notification per channel, tries to
 * send it, and keeps the result. A send failure never reaches the payment.
 */
public class NotificationService implements PaymentObserver {

    private static final Logger LOG = Logger.getLogger(NotificationService.class.getName());
    private static final List<Channel> CUSTOMER_CHANNELS = List.of(Channel.SMS, Channel.PUSH);

    private final NotificationRepository repository;
    private final Map<Channel, NotificationSender> senders;
    private final NotificationTemplates templates;
    private final Clock clock;
    private final RetryPolicy retryPolicy;
    private final List<Channel> channels;

    public NotificationService(
            NotificationRepository repository,
            Map<Channel, NotificationSender> senders,
            NotificationTemplates templates,
            Clock clock) {
        this(repository, senders, templates, clock, RetryPolicy.defaults());
    }

    public NotificationService(
            NotificationRepository repository,
            Map<Channel, NotificationSender> senders,
            NotificationTemplates templates,
            Clock clock,
            RetryPolicy retryPolicy) {
        this.repository = repository;
        this.senders = Map.copyOf(senders);
        this.templates = templates;
        this.clock = clock;
        this.retryPolicy = retryPolicy;
        this.channels = channelsFor(this.senders);
    }

    @Override
    public void onPaymentEvent(PaymentEvent event) {
        for (Channel channel : channels) {
            Optional<NotificationTemplate> template = templates.find(channel, event.type());
            if (template.isEmpty() || alreadyNotified(event, channel)) {
                continue;
            }
            Notification notification = Notification.create(
                    event.paymentId(),
                    event.accountId(),
                    channel,
                    template.get().render(event),
                    clock.instant());
            repository.save(notification);
            attemptSend(notification);
        }
    }

    /** Tries again the messages that failed earlier. Returns how many were tried. */
    public int retryFailed() {
        Instant now = clock.instant();
        int retried = 0;
        for (Notification notification : repository.findByStatus(NotificationStatus.PENDING)) {
            Instant nextTry = notification.lastAttemptAt().plus(retryPolicy.retryDelay());
            if (!nextTry.isAfter(now)) {
                attemptSend(notification);
                retried++;
            }
        }
        return retried;
    }

    /** SMS and push always; email only when an email provider is configured. */
    private static List<Channel> channelsFor(Map<Channel, NotificationSender> senders) {
        return senders.containsKey(Channel.EMAIL)
                ? List.of(Channel.SMS, Channel.PUSH, Channel.EMAIL)
                : CUSTOMER_CHANNELS;
    }

    private boolean alreadyNotified(PaymentEvent event, Channel channel) {
        return repository.findByPaymentId(event.paymentId()).stream()
                .anyMatch(existing -> existing.channel() == channel);
    }

    private void attemptSend(Notification notification) {
        try {
            NotificationSender sender = senders.get(notification.channel());
            if (sender == null) {
                throw new NotificationSendException("No sender for " + notification.channel());
            }
            sender.send(notification.accountId(), notification.channel(), notification.message());
            notification.markSent(clock.instant());
        } catch (NotificationSendException | RuntimeException ex) {
            LOG.log(Level.WARNING, "Could not send " + notification.channel() + " notification", ex);
            notification.recordFailure(clock.instant(), retryPolicy.maxRetries());
        }
        repository.save(notification);
    }
}
