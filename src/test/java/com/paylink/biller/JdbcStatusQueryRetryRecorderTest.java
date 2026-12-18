package com.paylink.biller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.biller.infrastructure.persistence.JdbcStatusQueryRetryRecorder;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

class JdbcStatusQueryRetryRecorderTest {

    @Test
    void recordInsertsAttemptWithExecutedAt() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        JdbcStatusQueryRetryRecorder recorder = new JdbcStatusQueryRetryRecorder(jdbc);

        UUID paymentId = UUID.randomUUID();
        Instant scheduledAt = Instant.parse("2026-12-15T10:00:00Z");
        Instant executedAt = Instant.parse("2026-12-15T10:01:00Z");

        recorder.record(paymentId, 1, scheduledAt, executedAt, "COMPLETED");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);

        verify(jdbc).update(sql.capture(), args.capture());

        assertTrue(sql.getValue().contains("INSERT INTO status_query_retry"));
        assertTrue(sql.getValue().contains("ON CONFLICT (payment_id, attempt_number)"));

        Object[] values = args.getValue();
        assertEquals(5, values.length);
        assertEquals(paymentId, values[0]);
        assertEquals(1, values[1]);
        assertEquals(Timestamp.from(scheduledAt), values[2]);
        assertEquals(Timestamp.from(executedAt), values[3]);
        assertEquals("COMPLETED", values[4]);
    }

    @Test
    void recordInsertsNullExecutedAtWhenNotYetExecuted() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        JdbcStatusQueryRetryRecorder recorder = new JdbcStatusQueryRetryRecorder(jdbc);

        UUID paymentId = UUID.randomUUID();
        Instant scheduledAt = Instant.parse("2026-12-15T10:05:00Z");

        recorder.record(paymentId, 2, scheduledAt, null, "SCHEDULED");

        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(anyString(), args.capture());

        Object[] values = args.getValue();
        assertEquals(paymentId, values[0]);
        assertEquals(2, values[1]);
        assertEquals(Timestamp.from(scheduledAt), values[2]);
        assertNull(values[3]);
        assertEquals("SCHEDULED", values[4]);
    }
}