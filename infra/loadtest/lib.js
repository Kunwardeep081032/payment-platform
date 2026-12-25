// Shared helpers for the load test scripts: creating users, logging in and funding wallets through the gateway.
import http from 'k6/http';
import { check, fail, sleep } from 'k6';

export const BASE = __ENV.BASE_URL || 'http://api-gateway:8080';
const JSON_HEADERS = { 'Content-Type': 'application/json' };

// Returns a random version-4 UUID, for unique emails, request ids and idempotency keys.
// Math.random is good enough here: the ids only need to be unique within a test run.
export function uuid() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
}

// Registers a new user with a unique email and logs in.
// Returns { id, token }; fails the whole test if either step fails, since nothing can run without users.
export function createUser(prefix) {
  const email = `${prefix}-${uuid()}@loadtest.local`;
  const password = 'load-test-password';
  const reg = http.post(`${BASE}/api/users`, JSON.stringify({ email, fullName: prefix, password }),
    { headers: JSON_HEADERS, tags: { name: 'setup' } });
  if (!check(reg, { 'user registered': (r) => r.status === 201 })) {
    fail(`registration failed: ${reg.status} ${reg.body}`);
  }
  const login = http.post(`${BASE}/api/auth/login`, JSON.stringify({ email, password }),
    { headers: JSON_HEADERS, tags: { name: 'setup' } });
  if (!check(login, { 'user logged in': (r) => r.status === 200 })) {
    fail(`login failed: ${login.status} ${login.body}`);
  }
  return { id: reg.json('id'), token: login.json('accessToken') };
}

// Adds test money to the user's own wallet (demo profile only).
// The wallet is created asynchronously from the user.registered event, so a 404 is retried for up to 30 seconds.
export function fund(user, amount) {
  const requestId = uuid();
  let res;
  for (let attempt = 0; attempt < 60; attempt++) {
    res = http.post(`${BASE}/api/ledger/top-ups`, JSON.stringify({ requestId, userId: user.id, amount }),
      { headers: auth(user), tags: { name: 'setup' } });
    if (res.status !== 404) break;
    sleep(0.5);
  }
  if (!check(res, { 'wallet funded': (r) => r.status === 204 })) {
    fail(`top-up failed: ${res.status} ${res.body}`);
  }
}

// Builds request headers carrying the user's access token.
// Every call other than registration and login needs one.
export function auth(user, extra = {}) {
  return Object.assign({ 'Content-Type': 'application/json', Authorization: `Bearer ${user.token}` }, extra);
}
