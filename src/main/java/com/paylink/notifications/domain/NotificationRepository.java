package com.paylink.notifications.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port for saving notifications. */
public interface NotificationRepository {

    Notification save(Notification notification);

    Optional<Notification> findById(UUID id);

    List<Notification> findByStatus(NotificationStatus status);

    List<Notification> findByPaymentId(UUID paymentId);
}
