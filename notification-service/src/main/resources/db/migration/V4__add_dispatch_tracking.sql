-- How many times a notification was handed to its worker, and when last. Reconciliation hands a notification
-- over again when no delivery report arrives in time, and gives up after a maximum number of dispatches.
ALTER TABLE notifications
    ADD COLUMN dispatch_count     INTEGER     NOT NULL DEFAULT 1,
    ADD COLUMN last_dispatched_at TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE INDEX ix_notifications_awaiting_report ON notifications (last_dispatched_at) WHERE status = 'PENDING';
