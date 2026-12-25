-- Ids of user and payment events already handled. Recorded in the same transaction as their effects,
-- so a redelivered event changes nothing.
CREATE TABLE processed_events (
    event_id     UUID        PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
