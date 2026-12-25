#!/usr/bin/env sh
# Prints how a load test run's payments settled, from the payment database's own timestamps:
# created_at when the API accepted the payment, updated_at when the saga marked it COMPLETED or FAILED.
# Usage: infra/loadtest/report.sh <run id printed by payments.js>
set -eu
RUN="${1:?usage: report.sh <run id>}"
docker exec -i payment-platform-postgres-1 psql -U postgres -d payments -v run="lt-${RUN}-%" <<'SQL'
\pset footer off
SELECT count(*)                                                        AS payments,
       count(*) FILTER (WHERE status = 'COMPLETED')                    AS completed,
       count(*) FILTER (WHERE status = 'PENDING')                      AS still_pending,
       round(count(*) / greatest(extract(epoch FROM max(created_at) - min(created_at)), 1)::numeric, 1)
                                                                       AS accepted_per_sec,
       round(count(*) FILTER (WHERE status = 'COMPLETED')
             / greatest(extract(epoch FROM max(updated_at) - min(created_at)), 1)::numeric, 1)
                                                                       AS settled_per_sec
FROM payments WHERE idempotency_key LIKE :'run';

SELECT round(percentile_cont(0.50) WITHIN GROUP (ORDER BY s)::numeric * 1000) AS settle_p50_ms,
       round(percentile_cont(0.95) WITHIN GROUP (ORDER BY s)::numeric * 1000) AS settle_p95_ms,
       round(percentile_cont(0.99) WITHIN GROUP (ORDER BY s)::numeric * 1000) AS settle_p99_ms,
       round(max(s)::numeric * 1000)                                          AS settle_max_ms
FROM (SELECT extract(epoch FROM updated_at - created_at) AS s
      FROM payments WHERE idempotency_key LIKE :'run' AND status = 'COMPLETED') t;
SQL
