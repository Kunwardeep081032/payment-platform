-- payer_id and payee_id are user-service ids. They live in another database, so no foreign key.
CREATE TABLE payments (
    id              UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    idempotency_key VARCHAR(100)   NOT NULL,
    payer_id        UUID           NOT NULL,
    payee_id        UUID           NOT NULL,
    amount          NUMERIC(19, 4) NOT NULL,
    currency        VARCHAR(3)     NOT NULL,
    status          VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    failure_reason  VARCHAR(500),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    -- A retried request reuses its key, so it cannot create a second payment
    CONSTRAINT uq_payments_idempotency UNIQUE (payer_id, idempotency_key),
    CONSTRAINT ck_payments_amount CHECK (amount > 0),
    CONSTRAINT ck_payments_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_payments_parties CHECK (payer_id <> payee_id),
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))
);

CREATE INDEX ix_payments_payer ON payments (payer_id, created_at DESC);
CREATE INDEX ix_payments_payee ON payments (payee_id, created_at DESC);
