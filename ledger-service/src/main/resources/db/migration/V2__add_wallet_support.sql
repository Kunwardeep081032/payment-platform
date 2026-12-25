-- Events are saved in the same transaction as the data they describe, then published to Kafka.
-- id is the event id that consumers use to spot duplicates.
CREATE TABLE outbox_events (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    event_type   VARCHAR(100) NOT NULL,
    aggregate_id UUID         NOT NULL,
    payload      JSONB        NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

CREATE INDEX ix_outbox_events_unpublished ON outbox_events (created_at) WHERE published_at IS NULL;

-- Events already handled. Insert the event id in the same transaction as its effects.
-- Needed for rejected payments: they leave no ledger transaction, so without this a
-- redelivered request could succeed after the payment was already reported as failed.
CREATE TABLE processed_events (
    event_id     UUID        PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- A transaction is now a payment or a top-up. reference_id is the payment id or the top-up request id.
ALTER TABLE ledger_transactions RENAME COLUMN payment_id TO reference_id;
ALTER TABLE ledger_transactions ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'PAYMENT';
ALTER TABLE ledger_transactions ALTER COLUMN type DROP DEFAULT;
ALTER TABLE ledger_transactions
    DROP CONSTRAINT uq_ledger_transactions_payment,
    ADD CONSTRAINT uq_ledger_transactions_reference UNIQUE (type, reference_id),
    ADD CONSTRAINT ck_ledger_transactions_type CHECK (type IN ('PAYMENT', 'TOP_UP'));

-- Balance = credits - debits. User wallets can never go below zero; the system account can,
-- because it is the other side of every top-up.
ALTER TABLE accounts
    ADD COLUMN type    VARCHAR(10)    NOT NULL DEFAULT 'USER',
    ADD COLUMN balance NUMERIC(19, 4) NOT NULL DEFAULT 0;

UPDATE accounts a
SET balance = (SELECT coalesce(sum(CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END), 0)
               FROM ledger_entries e
               WHERE e.account_id = a.id);

ALTER TABLE accounts
    ADD CONSTRAINT ck_accounts_type CHECK (type IN ('USER', 'SYSTEM')),
    ADD CONSTRAINT ck_accounts_no_overdraft CHECK (type = 'SYSTEM' OR balance >= 0);

-- Maintained here so the balance always matches the entries. Application code must treat it as
-- read-only, and must lock both accounts in id order before inserting entries to avoid deadlocks.
CREATE FUNCTION apply_ledger_entry() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE accounts
    SET balance = balance + CASE NEW.direction WHEN 'CREDIT' THEN NEW.amount ELSE -NEW.amount END
    WHERE id = NEW.account_id;
    RETURN NULL;
END;
$$;

CREATE TRIGGER trg_ledger_entries_apply_balance
    AFTER INSERT ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION apply_ledger_entry();

-- Funding account for INR top-ups
INSERT INTO accounts (id, owner_id, currency, type)
VALUES ('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', 'INR', 'SYSTEM');
