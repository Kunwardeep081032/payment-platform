-- For a refund, reference_id is the refund id and original_transaction_id is the payment being refunded.
-- It is posted as a debit to the payee and a credit to the payer.
ALTER TABLE ledger_transactions
    ADD COLUMN original_transaction_id UUID REFERENCES ledger_transactions (id),
    DROP CONSTRAINT ck_ledger_transactions_type,
    ADD CONSTRAINT ck_ledger_transactions_type CHECK (type IN ('PAYMENT', 'TOP_UP', 'REFUND')),
    ADD CONSTRAINT ck_ledger_transactions_original
        CHECK ((type = 'REFUND') = (original_transaction_id IS NOT NULL));

CREATE INDEX ix_ledger_transactions_original ON ledger_transactions (original_transaction_id)
    WHERE original_transaction_id IS NOT NULL;
