package com.paylink.notifications.infrastructure;

import com.paylink.notifications.domain.Notification;
import com.paylink.notifications.domain.NotificationRepository;
import com.paylink.notifications.domain.NotificationStatus;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps notifications in memory. Used by tests and until the database adapter exists. */
public class InMemoryNotificationRepository implements NotificationRepository {

    private final Map<UUID, Notification> store = new ConcurrentHashMap<>();

    @Override
    public Notification save(Notification notification) {
        store.put(notification.id(), notification);
        return notification;
    }

    @Override
    public Optional<Notification> findById(UUID id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<Notification> findByStatus(NotificationStatus status) {
        return store.values().stream().filter(n -> n.status() == status).toList();
    }

    @Override
    public List<Notification> findByPaymentId(UUID paymentId) {
        return store.values().stream().filter(n -> n.paymentId().equals(paymentId)).toList();
    }
}
