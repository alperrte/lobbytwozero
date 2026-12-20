// k6 yükü. Kullanım: k6 run -e SERVICE=... -e TARGET=... -e PEERS=... -e PHASE=warm|steady|max -e OUT=... load.js
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';

const { SERVICE, TARGET, PEERS, PHASE, OUT } = __ENV;
const SEEDED_USERS = 200;
// Öneri üretimi hesap başına dakikada 10 istekle sınırlı; sınıra takılmamak için geniş bir hesap kümesi kullanılır.
const RECOMMENDATION_USERS = 6000;
const TOKEN_REFRESH_MS = 30000;
const RATES = { 'performance-service': 60, 'hardware-service': 60, 'recommendation-service': 15, 'api-gateway': 200 };
const MAX_VUS = { 'performance-service': 16, 'hardware-service': 16, 'recommendation-service': 8, 'api-gateway': 32 };

const steady = (duration) => ({ executor: 'constant-arrival-rate', rate: RATES[SERVICE], timeUnit: '1s', duration,
  preAllocatedVUs: 20, maxVUs: 100 });
const scenarios = {
  warm: steady('30s'),
  steady: steady('60s'),
  max: { executor: 'constant-vus', vus: MAX_VUS[SERVICE], duration: '30s' },
};

export const options = {
  scenarios: { load: scenarios[PHASE] },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
  // Eşikler yalnız "api" etiketli ölçümlerin özette ayrı görünmesi içindir; token isteği ölçüme girmez.
  thresholds: { 'http_req_duration{kind:api}': ['max>=0'], 'http_reqs{kind:api}': ['count>=0'], 'checks{kind:api}': ['rate>=0'] },
};

const uuid = (prefix, number) => `${prefix}-0000-4000-8000-${number.toString(16).padStart(12, '0')}`;
const pick = (count) => 1 + Math.floor(Math.random() * count);
let session = { expires: 0 };

function token(user) {
  return http.get(`${PEERS}/bench/token?user=${user}`, { tags: { kind: 'token' } }).json('token');
}

function seededSession() {
  if (Date.now() >= session.expires) {
    const user = 1 + (exec.vu.idInTest - 1) % SEEDED_USERS;
    session = { user, token: token(user), expires: Date.now() + TOKEN_REFRESH_MS };
  }
  return session;
}

const choose = (choices) => choices[Math.floor(Math.random() * choices.length)];

const requests = {
  'performance-service': () => {
    const current = seededSession();
    const measured = `/api/v1/performance/sessions/${uuid('000000c1', current.user * 100 + 1)}`;
    return { token: current.token, path: choose(['/api/v1/performance/sessions', '/api/v1/performance/sessions', measured,
      `${measured}/stats`, `${measured}/series?metric=FPS`, '/api/v1/performance/stats', '/api/v1/performance/sync-consent']) };
  },
  'hardware-service': () => {
    const current = seededSession();
    return { token: current.token, path: choose([`/api/v1/hardware/catalog/products?category=CPU&page=${pick(20)}&size=20`,
      `/api/v1/hardware/catalog/products?q=model%20${pick(900)}&size=20`, '/api/v1/hardware/catalog/facets?category=CPU',
      `/api/v1/hardware/catalog/products/${uuid('000000f1', pick(20000))}`, '/api/v1/hardware/profiles',
      `/api/v1/hardware/profiles/${uuid('000000c1', current.user * 100 + 1)}`, '/api/v1/hardware/profiles/statistics']) };
  },
  'recommendation-service': () => ({ token: token(pick(RECOMMENDATION_USERS)), ...choose([
    { path: '/api/v1/recommendation/games', body: { size: 20 } }, { path: '/api/v1/recommendation/games', body: { genre: 'rpg', size: 50 } },
    { path: '/api/v1/recommendation/runs' }, { path: '/api/v1/recommendation/events?size=20' }]) }),
  'api-gateway': () => ({ cookie: seededSession().token, path: `/api/v1/library/bench?bytes=${choose([500, 4000, 40000])}` }),
};

export default function () {
  const { token: bearer, cookie, path, body } = requests[SERVICE]();
  const headers = bearer ? { Authorization: `Bearer ${bearer}` } : { Cookie: `ltz_access=${cookie}` };
  if (body) headers['Content-Type'] = 'application/json';
  const response = http.request(body ? 'POST' : 'GET', TARGET + path, body ? JSON.stringify(body) : null,
    { headers, tags: { kind: 'api', name: path.split('?')[0].replace(/[0-9a-f-]{36}/g, '{id}') } });
  const ok = check(response, { 200: (reply) => reply.status === 200 }, { kind: 'api' });
  if (!ok) console.error(`${response.status} ${response.error} ${path} ${String(response.body).slice(0, 200)}`);
}

export function handleSummary(data) {
  const values = (name) => data.metrics[`${name}{kind:api}`].values;
  const duration = values('http_req_duration');
  return { [OUT]: JSON.stringify({ requests: values('http_reqs').count, perSecond: values('http_reqs').rate,
    failureRate: 1 - values('checks').rate, dropped: data.metrics.dropped_iterations?.values.count ?? 0,
    p50: duration.med, p95: duration['p(95)'], p99: duration['p(99)'], max: duration.max }) };
}
