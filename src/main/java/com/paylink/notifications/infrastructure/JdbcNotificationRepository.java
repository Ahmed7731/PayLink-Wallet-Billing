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

/** Saves the rendered message and delivery attempts so scheduled retries survive an app restart. */
public class JdbcNotificationRepository implements NotificationRepository {

    private static final String SELECT = """
            SELECT n.delivery_id, n.payment_id, n.account_id, n.channel, t.code, n.rendered_message,
                   n.created_at, n.status, n.attempts, n.last_attempt_at
            FROM notification n JOIN notification_template t ON t.id = n.template_id
            WHERE n.delivery_id IS NOT NULL AND
            """;

    private final JdbcTemplate jdbc;

    public JdbcNotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Notification save(Notification n) {
        jdbc.update("""
                INSERT INTO notification (delivery_id, payment_id, account_id, template_id, channel,
                                          rendered_message, created_at, status, attempts, last_attempt_at)
                VALUES (?, ?, ?, (SELECT id FROM notification_template WHERE code = ?), ?, ?, ?, ?, ?, ?)
                ON CONFLICT (delivery_id) DO UPDATE SET
                    status = EXCLUDED.status, attempts = EXCLUDED.attempts, last_attempt_at = EXCLUDED.last_attempt_at
                """, n.id(), n.paymentId(), n.accountId(), n.templateCode(), n.channel().name(), n.message(),
                Timestamp.from(n.createdAt()), n.status().name(), n.attempts(),
                n.lastAttemptAt() == null ? null : Timestamp.from(n.lastAttemptAt()));
        return n;
    }

    @Override
    public Optional<Notification> findById(UUID id) {
        return jdbc.query(SELECT + "n.delivery_id = ?", JdbcNotificationRepository::map, id).stream().findFirst();
    }

    @Override
    public List<Notification> findByStatus(NotificationStatus status) {
        return jdbc.query(SELECT + "n.status = ?", JdbcNotificationRepository::map, status.name());
    }

    @Override
    public List<Notification> findByPaymentId(UUID paymentId) {
        return jdbc.query(SELECT + "n.payment_id = ?", JdbcNotificationRepository::map, paymentId);
    }

    private static Notification map(ResultSet rs, int rowNum) throws SQLException {
        Timestamp lastAttempt = rs.getTimestamp("last_attempt_at");
        return Notification.restore(rs.getObject("delivery_id", UUID.class), rs.getObject("payment_id", UUID.class),
                rs.getObject("account_id", UUID.class), Channel.valueOf(rs.getString("channel")),
                rs.getString("code"), rs.getString("rendered_message"), rs.getTimestamp("created_at").toInstant(),
                NotificationStatus.valueOf(rs.getString("status")), rs.getInt("attempts"),
                lastAttempt == null ? null : lastAttempt.toInstant());
    }
}
