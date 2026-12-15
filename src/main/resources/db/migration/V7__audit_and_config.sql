-- Audit log (who, when, why) and runtime configuration of the business rules.

CREATE TABLE audit_log (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_type VARCHAR(20) NOT NULL,
    actor_id VARCHAR(50) NOT NULL,
    action VARCHAR(50) NOT NULL,
    entity_type VARCHAR(30) NOT NULL,
    entity_id VARCHAR(50) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- audit_log points to a row of any table with entity_type (the table name) and entity_id (the row id).
CREATE INDEX idx_audit_entity ON audit_log (entity_type, entity_id);

CREATE TABLE config_setting (
    setting_key VARCHAR(100) PRIMARY KEY,
    setting_value VARCHAR(200) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Business rules of section 2.6 of the brief. An admin can change them without a redeploy (FR-24).
INSERT INTO config_setting (setting_key, setting_value) VALUES
    ('limit.daily.basic', '5000.00'),
    ('limit.daily.verified', '30000.00'),
    ('limit.single.min', '5.00'),
    ('limit.single.max', '10000.00'),
    ('velocity.max_payments', '5'),
    ('velocity.window_seconds', '60'),
    ('velocity.block_minutes', '10'),
    ('fee.fixed.amount', '2.50'),
    ('fee.percent.rate', '0.0150'),
    ('fee.percent.min', '1.00'),
    ('fee.tier.threshold', '200.00'),
    ('fee.tier.low', '2.00'),
    ('fee.tier.high', '4.00'),
    ('commission.rate', '0.40'),
    ('biller.timeout_seconds', '10'),
    ('unknown.retry_minutes', '1,5,15'),
    ('notification.max_retries', '3'),
    ('inquiry.validity_minutes', '10');

-- Demo staff accounts for the demo and the tests. The password of both is ChangeMe123! and must be changed
-- before any real use.
INSERT INTO staff_user (username, password_hash, role, active) VALUES
    ('admin', 'pbkdf2$120000$iFASoIAjlp55oJvJphdwUA==$y7pGlGiR+XnKni4ntyuwuoyDKF7Q8cDO2QzD1YWLets=', 'ADMIN', TRUE),
    ('support', 'pbkdf2$120000$iFASoIAjlp55oJvJphdwUA==$y7pGlGiR+XnKni4ntyuwuoyDKF7Q8cDO2QzD1YWLets=', 'SUPPORT', TRUE);
