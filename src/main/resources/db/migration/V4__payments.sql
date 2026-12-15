-- Payment Processing module. Status names are the 8 states of section 2.5 of the brief in upper case.

CREATE TABLE bill_inquiry (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    inquiry_reference VARCHAR(40) NOT NULL UNIQUE,
    account_id UUID NOT NULL REFERENCES account (id),
    biller_service_id BIGINT NOT NULL REFERENCES biller_service (id),
    input_values VARCHAR(500) NOT NULL,
    bill_amount NUMERIC(19, 2) NOT NULL,
    fee_amount NUMERIC(19, 2) NOT NULL,
    total_amount NUMERIC(19, 2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE payment (
    id UUID PRIMARY KEY,
    reference VARCHAR(30) NOT NULL UNIQUE,
    account_id UUID NOT NULL REFERENCES account (id),
    agent_id UUID REFERENCES account (id),
    biller_service_id BIGINT NOT NULL REFERENCES biller_service (id),
    inquiry_id BIGINT UNIQUE REFERENCES bill_inquiry (id),
    biller_reference VARCHAR(50),
    bill_amount NUMERIC(19, 2) NOT NULL CHECK (bill_amount > 0),
    fee_amount NUMERIC(19, 2) NOT NULL CHECK (fee_amount >= 0),
    total_amount NUMERIC(19, 2) NOT NULL CHECK (total_amount > 0),
    status VARCHAR(20) NOT NULL CHECK (status IN ('INITIATED', 'FUNDS_HELD', 'SENT_TO_BILLER', 'COMPLETED',
                                                  'FAILED', 'UNKNOWN', 'REJECTED', 'REFUNDED')),
    failure_reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- The fraud rules (daily limit, velocity) read the payments of one account by time.
CREATE INDEX idx_payment_account_created ON payment (account_id, created_at);
CREATE INDEX idx_payment_status ON payment (status);

CREATE TABLE payment_transition (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment (id),
    from_status VARCHAR(20),
    to_status VARCHAR(20) NOT NULL,
    reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_payment_transition_payment ON payment_transition (payment_id);

CREATE TABLE idempotency_record (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    payment_id UUID NOT NULL UNIQUE REFERENCES payment (id),
    idempotency_key VARCHAR(100) NOT NULL,
    request_fingerprint VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (account_id, idempotency_key)
);

CREATE TABLE refund_request (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payment (id),
    requested_by UUID NOT NULL REFERENCES account (id),
    decided_by BIGINT REFERENCES staff_user (id),
    status VARCHAR(10) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'DECLINED')),
    reason VARCHAR(255) NOT NULL,
    decision_reason VARCHAR(255),
    requested_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at TIMESTAMPTZ
);

-- Only one pending or approved refund request per payment.
CREATE UNIQUE INDEX one_open_refund_request ON refund_request (payment_id) WHERE status IN ('PENDING', 'APPROVED');
