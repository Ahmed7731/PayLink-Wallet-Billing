-- FR-12: "balanced postings". Before this migration a completed payment took the total out of the wallet of the
-- customer and credited only the fee income and the commission, so the bill amount disappeared from the ledger.
-- The money is not gone: it is owed to the biller. This migration adds that side of the entry.

ALTER TABLE ledger_entry DROP CONSTRAINT IF EXISTS ledger_entry_entry_type_check;
ALTER TABLE ledger_entry ADD CONSTRAINT ledger_entry_entry_type_check
    CHECK (entry_type IN ('TOPUP', 'HOLD', 'RELEASE', 'CHARGE', 'FEE_INCOME', 'COMMISSION', 'REFUND',
                          'BILLER_PAYABLE'));

-- The system wallet that holds what PayLink owes the billers. WalletService.BILLER_PAYABLE_WALLET_ID is this id.
INSERT INTO wallet (id, account_id, wallet_type, currency)
VALUES ('00000000-0000-0000-0000-000000000002', NULL, 'SYSTEM', 'EGP')
ON CONFLICT (id) DO NOTHING;
