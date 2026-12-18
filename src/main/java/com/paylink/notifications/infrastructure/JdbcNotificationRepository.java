package com.paylink.notifications.infrastructure;

import com.paylink.notifications.domain.Channel;
import com.paylink.notifications.domain.Notification;
import com.paylink.notifications.domain.NotificationRepository;
import com.paylink.notifications.domain.NotificationStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** Persists notifications in the notification table (FR-22, FR-23). */
public class JdbcNotificationRepository implements NotificationRepository {

    private static final String COLUMNS =
            "id, payment_id, account_id, channel, message, status, attempts, last_attempt_at, created_at";

    private final JdbcTemplate jdbc;

    public JdbcNotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Notification save(Notification n) {
        jdbc.update(
                "INSERT INTO notification (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) "
                        + "ON CONFLICT (id) DO UPDATE SET "
                        + "status = EXCLUDED.status, "
                        + "attempts = EXCLUDED.attempts, "
                        + "last_attempt_at = EXCLUDED.last_attempt_at",
                n.id(),
                n.paymentId(),
                n.accountId(),
                n.channel().name(),
                n.message(),
                n.status().name(),
                n.attempts(),
                n.lastAttemptAt() == null ? null : Timestamp.from(n.lastAttemptAt()),
                Timestamp.from(n.createdAt()));
        return n;
    }

    @Override
    public Optional<Notification> findById(UUID id) {
        return jdbc.query(
                        "SELECT " + COLUMNS + " FROM notification WHERE id = ?",
                        JdbcNotificationRepository::map,
                        id)
                .stream()
                .findFirst();
    }

    @Override
    public List<Notification> findByStatus(NotificationStatus status) {
        return jdbc.query(
                "SELECT " + COLUMNS + " FROM notification WHERE status = ? ORDER BY created_at, id",
                JdbcNotificationRepository::map,
                status.name());
    }

    @Override
    public List<Notification> findByPaymentId(UUID paymentId) {
        return jdbc.query(
                "SELECT " + COLUMNS + " FROM notification WHERE payment_id = ? ORDER BY created_at, id",
                JdbcNotificationRepository::map,
                paymentId);
    }

    private static Notification map(ResultSet rs, int rowNum) throws SQLException {
        Timestamp lastAttemptAt = rs.getTimestamp("last_attempt_at");
        return Notification.restore(
                rs.getObject("id", UUID.class),
                rs.getObject("payment_id", UUID.class),
                rs.getObject("account_id", UUID.class),
                Channel.valueOf(rs.getString("channel")),
                rs.getString("message"),
                NotificationStatus.valueOf(rs.getString("status")),
                rs.getInt("attempts"),
                lastAttemptAt == null ? null : lastAttemptAt.toInstant(),
                rs.getTimestamp("created_at").toInstant());
    }
}