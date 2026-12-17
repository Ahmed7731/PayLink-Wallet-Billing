-- Reconciliation support columns:
-- reconciled_at marks a settlement file that has been compared with PayLink payments.
-- settlement_file_id lets the report list all differences of one file.
-- MISSING_IN_SETTLEMENT has no settlement_record_id, so that column becomes nullable.

ALTER TABLE settlement_file
    ADD COLUMN reconciled_at TIMESTAMPTZ;

ALTER TABLE reconciliation_difference
    ADD COLUMN settlement_file_id BIGINT REFERENCES settlement_file (id);

ALTER TABLE reconciliation_difference
    ALTER COLUMN settlement_record_id DROP NOT NULL;

CREATE UNIQUE INDEX uq_settlement_file_biller_date_name
    ON settlement_file (biller_id, business_date, file_name);

CREATE INDEX idx_reconciliation_difference_file ON reconciliation_difference (settlement_file_id);