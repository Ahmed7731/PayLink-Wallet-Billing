package com.paylink.common.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Stores audit records in the table audit_log. It joins the transaction that is already running.
 */
@Repository
public class JdbcAuditRecorder implements AuditRecorder {

    private final JdbcTemplate jdbc;

    public JdbcAuditRecorder(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void record(String actorType, String actorId, String action, String entityType, String entityId,
                       String reason) {
        jdbc.update("INSERT INTO audit_log (actor_type, actor_id, action, entity_type, entity_id, reason)"
                + " VALUES (?, ?, ?, ?, ?, ?)",
                actorType, actorId, action, entityType, entityId, reason == null ? "-" : reason);
    }
}
