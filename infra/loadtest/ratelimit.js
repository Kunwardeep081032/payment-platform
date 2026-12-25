// Rate limit demo: one user sends requests as fast as it can; with the default limit of 120 per minute,
// the gateway must let 120 through and refuse the rest with 429 and Retry-After.
import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';
import { BASE, auth, createUser } from './lib.js';

const allowed = new Counter('requests_allowed');
const refused = new Counter('requests_refused_429');
const LIMIT = Number(__ENV.USER_LIMIT || 120);

export const options = {
  scenarios: { burst: { executor: 'shared-iterations', vus: 10, iterations: LIMIT * 2, maxDuration: '50s' } },
  thresholds: {
    // Exactly LIMIT requests get through within the window; everything beyond is refused
    requests_allowed: [`count==${LIMIT}`],
    requests_refused_429: [`count==${LIMIT}`],
  },
};

// Creates the single user whose requests are counted.
// Uses two of the ten login attempts allowed per minute.
export function setup() {
  return { user: createUser('ratelimit') };
}

// Reads the user's own profile; counts whether the gateway allowed or refused it.
// A refusal must say when to retry.
export default function (data) {
  const res = http.get(`${BASE}/api/users/${data.user.id}`, { headers: auth(data.user), tags: { name: 'burst' } });
  if (res.status === 200) {
    allowed.add(1);
  } else if (res.status === 429) {
    refused.add(1);
    check(res, { '429 has Retry-After': (r) => Number(r.headers['Retry-After']) > 0 });
  }
}
