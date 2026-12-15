-- Accounts module: staff, accounts, wallets, verification requests, blocks.
-- Timestamps are TIMESTAMPTZ, so the velocity rule and the daily limit never depend on the server time zone.

CREATE TABLE staff_user (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(10) NOT NULL CHECK (role IN ('ADMIN', 'SUPPORT')),
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE account (
    id UUID PRIMARY KEY,
    account_type VARCHAR(10) NOT NULL CHECK (account_type IN ('CUSTOMER', 'AGENT')),
    name VARCHAR(100) NOT NULL,
    phone VARCHAR(20) NOT NULL UNIQUE,
    email VARCHAR(100),
    password_hash VARCHAR(100) NOT NULL,
    verification_level VARCHAR(10) CHECK (verification_level IN ('BASIC', 'VERIFIED')),
    shop_name VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK ((account_type = 'CUSTOMER' AND verification_level IS NOT NULL)
        OR (account_type = 'AGENT' AND verification_level IS NULL))
);

CREATE TABLE wallet (
    id UUID PRIMARY KEY,
    account_id UUID UNIQUE REFERENCES account (id),
    wallet_type VARCHAR(10) NOT NULL CHECK (wallet_type IN ('CUSTOMER', 'AGENT', 'SYSTEM')),
    currency CHAR(3) NOT NULL DEFAULT 'EGP',
    CHECK ((wallet_type = 'SYSTEM' AND account_id IS NULL) OR (wallet_type <> 'SYSTEM' AND account_id IS NOT NULL))
);

CREATE TABLE verification_request (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    decided_by BIGINT REFERENCES staff_user (id),
    status VARCHAR(10) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requested_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX one_pending_verification_request ON verification_request (account_id) WHERE status = 'PENDING';

CREATE TABLE account_block (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    unblocked_by BIGINT REFERENCES staff_user (id),
    source VARCHAR(20) NOT NULL CHECK (source IN ('VELOCITY_RULE', 'SUPPORT')),
    reason VARCHAR(255) NOT NULL,
    blocked_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    blocked_until TIMESTAMPTZ
);

CREATE INDEX idx_account_block_account ON account_block (account_id);

-- The wallet of PayLink itself that receives the service fees. WalletService.FEE_INCOME_WALLET_ID is this id.
INSERT INTO wallet (id, account_id, wallet_type, currency)
VALUES ('00000000-0000-0000-0000-000000000001', NULL, 'SYSTEM', 'EGP');
