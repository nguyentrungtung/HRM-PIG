// NFR-02 attendance peak load test (TASK-045 AC2): 5,000 web punches / 15 min, p95 < 1s, error < 1%.
// Run via: BASE_URL=https://host.docker.internal:18443 PERF_MODE=burst PERF_PASSWORD=<seed-pw> \
//          PERF_INSECURE_SKIP_TLS=true .agent/scripts/kit-run perf
// Note: On Docker Desktop macOS with the grafana/k6 container fallback, target host.docker.internal
// instead of localhost/127.0.0.1.
import http from 'k6/http';
import { check } from 'k6';

const BASE = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
const MODE = (__ENV.PERF_MODE || 'nfr02').toLowerCase();
const PERF_PASSWORD = (__ENV.PERF_PASSWORD || '').trim();
const DEFAULT_USERS = [
  'hr.pig@hrm.local',
  'quanly.pig@hrm.local',
  'nhanvien.pig@hrm.local',
  'hr.feed@hrm.local',
  'quanly.feed@hrm.local',
  'nhanvien.feed@hrm.local',
];
const USERS = (__ENV.PERF_USERS || '')
  .split(',')
  .map((u) => u.trim())
  .filter((u) => u.length > 0);
const USER_POOL = USERS.length > 0 ? USERS : DEFAULT_USERS;

const PUNCH_PAYLOAD = JSON.stringify({
  latitude: 21.028511,
  longitude: 105.804817,
});

const SCENARIOS = {
  // Exact NFR-02 target: 334 req/min * 15m ~= 5,010 web punches in 15 minutes
  nfr02: {
    executor: 'constant-arrival-rate',
    rate: 334,
    timeUnit: '1m',
    duration: '15m',
    preAllocatedVUs: 12,
    maxVUs: 50,
  },
  // Compressed 9x burst: 5,000 web punches in 100 seconds (50 req/s)
  burst: {
    executor: 'constant-arrival-rate',
    rate: 50,
    timeUnit: '1s',
    duration: '100s',
    preAllocatedVUs: 24,
    maxVUs: 80,
  },
  // Quick smoke check: 150 punches over 30s
  smoke: {
    executor: 'constant-arrival-rate',
    rate: 5,
    timeUnit: '1s',
    duration: '30s',
    preAllocatedVUs: 6,
    maxVUs: 20,
  },
};

const MIN_PUNCHES = {
  nfr02: 5000,
  burst: 5000,
  smoke: 140,
};

if (!SCENARIOS[MODE]) {
  throw new Error(
    `Unsupported PERF_MODE="${MODE}". Expected one of: ${Object.keys(SCENARIOS).join(', ')}`,
  );
}

if (!PERF_PASSWORD) {
  throw new Error(
    'PERF_PASSWORD env var is required (never hardcoded). Provide the synthetic seed/staging password before running k6.',
  );
}

export const options = {
  insecureSkipTLSVerify: __ENV.PERF_INSECURE_SKIP_TLS === 'true',
  setupTimeout: '60s',
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'],
  scenarios: {
    attendance_checkin: SCENARIOS[MODE],
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000'],
    'http_req_duration{name:punch}': ['p(95)<1000'],
    'http_reqs{name:punch}': [`count>=${MIN_PUNCHES[MODE]}`],
    checks: ['rate>0.99'],
  },
};

function firstCookieValue(jar, url, name) {
  const cookies = jar.cookiesForURL(url);
  if (cookies[name] && cookies[name].length > 0) {
    return cookies[name][0];
  }
  return null;
}

export function setup() {
  const health = http.get(`${BASE}/api/v1/health`, { tags: { name: 'health' } });
  if (health.status !== 200) {
    throw new Error(`Health check failed (${health.status}) at ${BASE}/api/v1/health`);
  }

  const sessions = [];
  for (const email of USER_POOL) {
    const jar = new http.CookieJar();
    const csrfRes = http.get(`${BASE}/api/v1/auth/csrf`, {
      jar,
      tags: { name: 'csrf' },
    });
    const csrfToken = firstCookieValue(jar, `${BASE}/api/v1/auth/csrf`, 'XSRF-TOKEN');
    if ((csrfRes.status !== 204 && csrfRes.status !== 200) || !csrfToken) {
      throw new Error(
        `Failed to acquire CSRF token for ${email}: status=${csrfRes.status}, hasToken=${Boolean(csrfToken)}`,
      );
    }

    const loginRes = http.post(
      `${BASE}/api/v1/auth/login`,
      JSON.stringify({ email, password: PERF_PASSWORD }),
      {
        jar,
        headers: {
          'Content-Type': 'application/json',
          'X-XSRF-TOKEN': csrfToken,
        },
        tags: { name: 'login' },
      },
    );
    if (loginRes.status !== 204) {
      throw new Error(`Login failed for ${email}: status=${loginRes.status} body=${loginRes.body}`);
    }

    const sessionId = firstCookieValue(jar, `${BASE}/api/v1/attendance/punches`, 'SESSION');
    const postLoginXsrf =
      firstCookieValue(jar, `${BASE}/api/v1/attendance/punches`, 'XSRF-TOKEN') || csrfToken;
    if (!sessionId) {
      throw new Error(`Missing SESSION cookie after login for ${email}`);
    }

    // Preflight + warmup punch: verifies account has linked employee + allowed location before timed load
    const warmupRes = http.post(`${BASE}/api/v1/attendance/punches`, PUNCH_PAYLOAD, {
      jar: new http.CookieJar(),
      headers: {
        'Content-Type': 'application/json',
        'X-XSRF-TOKEN': postLoginXsrf,
        Cookie: `SESSION=${sessionId}; XSRF-TOKEN=${postLoginXsrf}`,
      },
      tags: { name: 'warmup' },
    });
    if (warmupRes.status !== 201 && warmupRes.status !== 200) {
      throw new Error(
        `Preflight punch failed for ${email}: status=${warmupRes.status} body=${warmupRes.body}`,
      );
    }

    sessions.push({ email, sessionId, xsrf: postLoginXsrf });
  }

  return { sessions };
}

export default function (data) {
  const idx = (__VU + __ITER) % data.sessions.length;
  const session = data.sessions[idx];

  const punchRes = http.post(`${BASE}/api/v1/attendance/punches`, PUNCH_PAYLOAD, {
    jar: new http.CookieJar(),
    headers: {
      'Content-Type': 'application/json',
      'X-XSRF-TOKEN': session.xsrf,
      Cookie: `SESSION=${session.sessionId}; XSRF-TOKEN=${session.xsrf}`,
    },
    tags: { name: 'punch' },
  });

  check(punchRes, {
    'punch status is 201 or 200': (r) => r.status === 201 || r.status === 200,
    'punch returns record id': (r) => {
      try {
        return Boolean(r.json('id'));
      } catch (_) {
        return false;
      }
    },
  });

  if (__ITER % 50 === 0) {
    const healthRes = http.get(`${BASE}/api/v1/health`, {
      jar: new http.CookieJar(),
      tags: { name: 'health' },
    });
    check(healthRes, {
      'health status is 200': (r) => r.status === 200,
    });
  }
}
