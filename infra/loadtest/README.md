# Load tests

Two [k6](https://k6.io) scripts that run against the full platform in Docker. k6 itself runs in a container on the
Compose network, so nothing needs installing.

| Script | What it shows |
|---|---|
| `payments.js` | Throughput and latency. New payments arrive at a fixed rate (an open model, like real traffic) with no polling. k6 measures the API; `report.sh` reads the end-to-end settle time from the payment database afterwards. |
| `ratelimit.js` | The rate limiter under a burst: one user sends twice its limit; exactly the limit gets through and the rest gets `429` with `Retry-After`. |
| `report.sh` | Settle statistics for one `payments.js` run: completed, still pending, settled per second, p50/p95/p99. |

## 1. Start the platform

```bash
mvn -DskipTests package
docker compose -f infra/docker-compose.yml --profile apps up -d --build
```

## 2. Throughput test

The rate limiter would otherwise cap the load (10 logins and 120 requests per minute), so start the gateway with
the limits raised for this run:

```bash
GATEWAY_AUTH_LIMIT=100000 GATEWAY_USER_LIMIT=100000 \
  docker compose -f infra/docker-compose.yml --profile apps up -d api-gateway

docker run --rm -i --network payment-platform_default -v "$PWD/infra/loadtest:/scripts" \
  grafana/k6:0.55.0 run /scripts/payments.js
```

Options, passed as `-e NAME=value` after `run`: `RATE` (new payments per second, default 20), `DURATION`
(default `2m`), `USERS` (default 50) and `RUN` (an id for this run; random by default, printed at the start).

k6 reports the API latency (`http_req_duration{name:create payment}`) and whether it kept up with the arrival
rate (`dropped_iterations`). When the run ends, give the platform a few seconds to finish settling, then:

```bash
infra/loadtest/report.sh <run id>
```

This prints how many payments completed, the settle rate, and settle-time percentiles, measured from each
payment's `created_at` to the moment the saga marked it `COMPLETED`. Increase `RATE` until `still_pending`
stays above zero or the settle rate falls below the arrival rate: that is the platform's capacity on your machine.

## 3. Rate limit test

Put the default limits back first:

```bash
docker compose -f infra/docker-compose.yml --profile apps up -d api-gateway

docker run --rm -i --network payment-platform_default -v "$PWD/infra/loadtest:/scripts" \
  grafana/k6:0.55.0 run /scripts/ratelimit.js
```

The thresholds pass only if exactly 120 requests are allowed and 120 refused.
