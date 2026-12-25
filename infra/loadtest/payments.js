// Throughput test: new payments arrive at a fixed rate (an open model, like real traffic), with no polling.
// The API latency is measured here; the end-to-end settle time is measured afterwards from the database by
// report.sh, so the test does not add load of its own while it measures.
// Run with the gateway limits raised, otherwise the rate limiter caps the load (see README.md in this folder).
import http from 'k6/http';
import { check } from 'k6';
import { BASE, auth, createUser, fund, uuid } from './lib.js';

const USERS = Number(__ENV.USERS || 50);
const RATE = Number(__ENV.RATE || 20);
// Marks this run's payments (in their idempotency keys) so report.sh can find them
const RUN = __ENV.RUN || uuid().slice(0, 8);

export const options = {
  setupTimeout: '5m',
  scenarios: {
    payments: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: __ENV.DURATION || '2m',
      preAllocatedVUs: 50,
      maxVUs: 300,
    },
  },
  thresholds: {
    'http_req_failed{name:create payment}': ['rate<0.01'],
    'http_req_duration{name:create payment}': ['p(95)<500'],
    // k6 had to skip iterations: the API could not keep up with the arrival rate
    dropped_iterations: ['count==0'],
  },
};

// Creates the users, then funds them once all exist (wallets are created asynchronously).
// Prints the run id, which report.sh needs.
export function setup() {
  const users = [];
  for (let i = 0; i < USERS; i++) {
    users.push(createUser(`load${i}`));
  }
  users.forEach((user) => fund(user, 100000));
  console.log(`run id: ${RUN} (rate ${RATE}/s)`);
  return { users };
}

// One arrival: a random user pays 1 INR to the next user in the ring.
// Only the API call is timed here; settling happens asynchronously through Kafka and the ledger.
export default function (data) {
  const index = Math.floor(Math.random() * data.users.length);
  const payer = data.users[index];
  const payee = data.users[(index + 1) % data.users.length];
  const res = http.post(`${BASE}/api/payments`,
    JSON.stringify({ payerId: payer.id, payeeId: payee.id, amount: 1, currency: 'INR' }),
    { headers: auth(payer, { 'Idempotency-Key': `lt-${RUN}-${uuid()}` }), tags: { name: 'create payment' } });
  check(res, { 'payment accepted (201)': (r) => r.status === 201 });
}
