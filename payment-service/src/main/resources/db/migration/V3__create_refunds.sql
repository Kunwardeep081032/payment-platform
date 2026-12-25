-- Total of pending and completed refunds. Maintained by the trigger below; read-only for application code.
ALTER TABLE payments
    ADD COLUMN refunded_amount NUMERIC(19, 4) NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_payments_refunded CHECK (refunded_amount BETWEEN 0 AND amount);

-- A payment can have several partial refunds. Currency is always that of the payment.
CREATE TABLE refunds (
    id              UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id      UUID           NOT NULL REFERENCES payments (id),
    idempotency_key VARCHAR(100)   NOT NULL,
    amount          NUMERIC(19, 4) NOT NULL,
    reason          VARCHAR(500),
    status          VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    failure_reason  VARCHAR(500),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_refunds_idempotency UNIQUE (payment_id, idempotency_key),
    CONSTRAINT ck_refunds_amount CHECK (amount > 0),
    CONSTRAINT ck_refunds_status CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))
);

-- Reserves the amount when a refund is requested and releases it if the refund fails.
-- Updating the payment row locks it, so concurrent refunds cannot exceed the payment.
CREATE FUNCTION apply_refund() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'refunds cannot be deleted';
    END IF;

    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'PENDING' THEN
            RAISE EXCEPTION 'a new refund must be PENDING';
        END IF;
        UPDATE payments SET refunded_amount = refunded_amount + NEW.amount
        WHERE id = NEW.payment_id AND status = 'COMPLETED';
        IF NOT FOUND THEN
            RAISE EXCEPTION 'payment % is not a completed payment', NEW.payment_id;
        END IF;
        RETURN NEW;
    END IF;

    IF NEW.payment_id <> OLD.payment_id OR NEW.amount <> OLD.amount THEN
        RAISE EXCEPTION 'refund payment and amount cannot be changed';
    END IF;
    IF NEW.status <> OLD.status THEN
        IF OLD.status <> 'PENDING' THEN
            RAISE EXCEPTION 'refund % is already %', OLD.id, OLD.status;
        END IF;
        IF NEW.status = 'FAILED' THEN
            UPDATE payments SET refunded_amount = refunded_amount - OLD.amount WHERE id = OLD.payment_id;
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_refunds_apply
    BEFORE INSERT OR UPDATE OR DELETE ON refunds
    FOR EACH ROW EXECUTE FUNCTION apply_refund();
