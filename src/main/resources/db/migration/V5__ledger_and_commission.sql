-- Ledger of the Accounts and Wallet module, plus holds and agent commissions.
-- A balance is the sum of the ledger entries of a wallet. Entries are never updated or deleted.

CREATE TABLE ledger_entry (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    wallet_id UUID NOT NULL REFERENCES wallet (id),
    payment_id UUID REFERENCES payment (id),
    agent_id UUID REFERENCES account (id),
    bucket VARCHAR(10) NOT NULL CHECK (bucket IN ('AVAILABLE', 'HELD')),
    entry_type VARCHAR(20) NOT NULL CHECK (entry_type IN ('TOPUP', 'HOLD', 'RELEASE', 'CHARGE', 'FEE_INCOME',
                                                          'COMMISSION', 'REFUND')),
    amount NUMERIC(19, 2) NOT NULL CHECK (amount <> 0),
    reason VARCHAR(255) NOT NULL,
    reference VARCHAR(50),
    top_up_source VARCHAR(20) CHECK (top_up_source IN ('CARD', 'AGENT_CASH')),
    created_by VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_ledger_wallet_bucket ON ledger_entry (wallet_id, bucket);
CREATE INDEX idx_ledger_wallet_created ON ledger_entry (wallet_id, created_at DESC, id DESC);
CREATE INDEX idx_ledger_payment ON ledger_entry (payment_id);

CREATE TABLE hold (
    id UUID PRIMARY KEY,
    wallet_id UUID NOT NULL REFERENCES wallet (id),
    payment_id UUID NOT NULL UNIQUE REFERENCES payment (id),
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    status VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE', 'CAPTURED', 'RELEASED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    released_at TIMESTAMPTZ
);

CREATE INDEX idx_hold_wallet ON hold (wallet_id);

CREATE TABLE commission (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id UUID NOT NULL UNIQUE REFERENCES payment (id),
    agent_id UUID NOT NULL REFERENCES account (id),
    amount NUMERIC(19, 2) NOT NULL CHECK (amount >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
