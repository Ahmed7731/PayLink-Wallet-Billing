-- Biller Catalog and Fees modules.

CREATE TABLE biller (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    protocol_type VARCHAR(30) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE biller_service (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    biller_id BIGINT NOT NULL REFERENCES biller (id),
    name VARCHAR(100) NOT NULL,
    service_type VARCHAR(30) NOT NULL,
    min_amount NUMERIC(19, 2) NOT NULL CHECK (min_amount >= 0),
    max_amount NUMERIC(19, 2) NOT NULL CHECK (max_amount >= min_amount),
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_biller_service_biller ON biller_service (biller_id);

CREATE TABLE biller_service_field (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    biller_service_id BIGINT NOT NULL REFERENCES biller_service (id),
    field_name VARCHAR(50) NOT NULL,
    label VARCHAR(100) NOT NULL,
    format VARCHAR(100),
    required BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (biller_service_id, field_name)
);

CREATE TABLE fee_rule (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    biller_service_id BIGINT NOT NULL UNIQUE REFERENCES biller_service (id),
    strategy_type VARCHAR(20) NOT NULL CHECK (strategy_type IN ('FIXED', 'PERCENTAGE', 'TIERED')),
    fixed_fee NUMERIC(19, 2),
    percent_rate NUMERIC(6, 4),
    min_fee NUMERIC(19, 2),
    tier_threshold NUMERIC(19, 2),
    low_fee NUMERIC(19, 2),
    high_fee NUMERIC(19, 2)
);

CREATE TABLE promotion (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    biller_id BIGINT NOT NULL REFERENCES biller (id),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK (end_date >= start_date)
);
