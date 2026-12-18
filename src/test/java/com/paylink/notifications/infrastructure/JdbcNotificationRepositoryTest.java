package com.paylink.notifications.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.notifications.domain.Channel;
import com.paylink.notifications.domain.Notification;
import com.paylink.notifications.domain.NotificationStatus;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JdbcNotificationRepositoryTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final JdbcNotificationRepository repository = new JdbcNotificationRepository(jdbc);

    private ResultSet resultSet(Notification n) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject("id", UUID.class)).thenReturn(n.id());
        when(rs.getObject("payment_id", UUID.class)).thenReturn(n.paymentId());
        when(rs.getObject("account_id", UUID.class)).thenReturn(n.accountId());
        when(rs.getString("channel")).thenReturn(n.channel().name());
        when(rs.getString("message")).thenReturn(n.message());
        when(rs.getString("status")).thenReturn(n.status().name());
        when(rs.getInt("attempts")).thenReturn(n.attempts());
        when(rs.getTimestamp("last_attempt_at")).thenReturn(
                n.lastAttemptAt() == null ? null : Timestamp.from(n.lastAttemptAt()));
        when(rs.getTimestamp("created_at")).thenReturn(Timestamp.from(n.createdAt()));
        return rs;
    }

    @Test
    void saveInsertsAllFields() {
        UUID paymentId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-12T10:00:00Z");
        Notification n = Notification.create(paymentId, accountId, Channel.SMS, "message", now);
        n.markSent(now.plusSeconds(5));

        repository.save(n);

        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(anyString(), args.capture());
        Object[] values = args.getValue();
        assertEquals(9, values.length);
        assertEquals(n.id(), values[0]);
        assertEquals(paymentId, values[1]);
        assertEquals(accountId, values[2]);
        assertEquals("SMS", values[3]);
        assertEquals("message", values[4]);
        assertEquals("SENT", values[5]);
        assertEquals(1, values[6]);
        assertEquals(Timestamp.from(n.lastAttemptAt()), values[7]);
        assertEquals(Timestamp.from(now), values[8]);
    }

    @Test
    void findByIdMapsRow() throws Exception {
        Instant now = Instant.parse("2026-12-12T10:00:00Z");
        Notification expected = Notification.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                Channel.PUSH, "hello", NotificationStatus.PENDING, 2, now, now);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(inv -> {
                    RowMapper<Notification> mapper = inv.getArgument(1);
                    return List.of(mapper.mapRow(resultSet(expected), 0));
                });

        Optional<Notification> found = repository.findById(expected.id());

        assertTrue(found.isPresent());
        assertEquals(expected.id(), found.get().id());
        assertEquals("PUSH", found.get().channel().name());
        assertEquals(2, found.get().attempts());
        assertEquals(NotificationStatus.PENDING, found.get().status());
    }

    @Test
    void findByStatusAndPaymentIdDelegateToQuery() throws Exception {
        Instant now = Instant.parse("2026-12-12T10:00:00Z");
        Notification expected = Notification.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                Channel.SMS, "hello", NotificationStatus.PENDING, 0, null, now);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(inv -> {
                    RowMapper<Notification> mapper = inv.getArgument(1);
                    return List.of(mapper.mapRow(resultSet(expected), 0));
                });

        assertEquals(1, repository.findByStatus(NotificationStatus.PENDING).size());
        assertEquals(1, repository.findByPaymentId(expected.paymentId()).size());
        verify(jdbc).query(anyString(), any(RowMapper.class), eq("PENDING"));
        verify(jdbc).query(anyString(), any(RowMapper.class), eq(expected.paymentId()));
    }
}