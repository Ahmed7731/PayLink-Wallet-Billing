-- Biller Integration, Notifications and Reconciliation modules.

CREATE TABLE biller_callback_event (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id UUID REFERENCES payment (id),
    event_id VARCHAR(100) NOT NULL UNIQUE,
    biller_reference VARCHAR(50) NOT NULL,
    outcome VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('RECEIVED', 'APPLIED', 'IGNORED_DUPLICATE')),
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE status_query_retry (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment (id),
    attempt_number INTEGER NOT NULL CHECK (attempt_number > 0),
    scheduled_at TIMESTAMPTZ NOT NULL,
    executed_at TIMESTAMPTZ,
    result VARCHAR(20),
    UNIQUE (payment_id, attempt_number)
);

CREATE TABLE notification_template (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    channel VARCHAR(10) NOT NULL CHECK (channel IN ('SMS', 'EMAIL', 'PUSH')),
    event_type VARCHAR(30) NOT NULL,
    body VARCHAR(500) NOT NULL
);

CREATE TABLE notification (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment (id),
    account_id UUID NOT NULL REFERENCES account (id),
    template_id BIGINT NOT NULL REFERENCES notification_template (id),
    channel VARCHAR(10) NOT NULL CHECK (channel IN ('SMS', 'EMAIL', 'PUSH')),
    status VARCHAR(15) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'UNDELIVERED')),
    attempts INTEGER NOT NULL DEFAULT 0,
    last_attempt_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_notification_status ON notification (status);

CREATE TABLE settlement_file (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    biller_id BIGINT NOT NULL REFERENCES biller (id),
    business_date DATE NOT NULL,
    file_name VARCHAR(200) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE settlement_record (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    settlement_file_id BIGINT NOT NULL REFERENCES settlement_file (id),
    biller_reference VARCHAR(50) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    status VARCHAR(20) NOT NULL
);

CREATE TABLE reconciliation_difference (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    settlement_record_id BIGINT NOT NULL REFERENCES settlement_record (id),
    payment_id UUID REFERENCES payment (id),
    reviewed_by BIGINT REFERENCES staff_user (id),
    difference_type VARCHAR(30) NOT NULL,
    review_status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
