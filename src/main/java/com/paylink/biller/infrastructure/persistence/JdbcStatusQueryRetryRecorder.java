package com.paylink.biller.infrastructure.persistence;

import com.paylink.biller.application.StatusQueryRetryRecorder;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcStatusQueryRetryRecorder implements StatusQueryRetryRecorder {

    private final JdbcTemplate jdbc;

    public JdbcStatusQueryRetryRecorder(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void record(UUID paymentId, int attemptNumber, Instant scheduledAt,
                       Instant executedAt, String result) {
        jdbc.update(
                "INSERT INTO status_query_retry "
                        + "(payment_id, attempt_number, scheduled_at, executed_at, result) "
                        + "VALUES (?, ?, ?, ?, ?) "
                        + "ON CONFLICT (payment_id, attempt_number) DO UPDATE SET "
                        + "executed_at = EXCLUDED.executed_at, result = EXCLUDED.result",
                paymentId,
                attemptNumber,
                Timestamp.from(scheduledAt),
                executedAt == null ? null : Timestamp.from(executedAt),
                result);
    }
}