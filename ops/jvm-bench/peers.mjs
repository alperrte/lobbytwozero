// load.js senaryolarında ölçülen servisin çağırdığı Auth/User/Game/Library/Review/Event/Social uçlarının sahtesi.
// İmza anahtarı yalnız bellekte üretilir; yanıtlar ilgili servis testlerindeki sözleşme şekillerindedir.
import { createServer } from 'node:http';
import { createSign, generateKeyPairSync, randomUUID } from 'node:crypto';

const PORT = 9000;
const KEY_ID = 'ltz-bench';
const TOKEN_SECONDS = 60;
const GENRES = ['rpg', 'action', 'strategy'];
const CATALOG_GAMES = 150;
// Yükteki hesapların (1-6000) dışında olmalı: kendini engelleyen hesap yanıtını servis haklı olarak 503 ile reddeder.
const OTHER_USERS = 900_000;
const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 3072 });
const jwks = { keys: [{ ...publicKey.export({ format: 'jwk' }), kid: KEY_ID, alg: 'RS256', use: 'sig' }] };

const base64 = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');
const uuid = (prefix, number) => `${prefix}-0000-4000-8000-${number.toString(16).padStart(12, '0')}`;
const gameId = (number) => uuid('0000009a', number);

function sign(type, claims) {
  const now = Math.floor(Date.now() / 1000);
  const body = `${base64({ alg: 'RS256', typ: type, kid: KEY_ID })}.${base64({
    iss: 'ltz-auth', iat: now, nbf: now, exp: now + TOKEN_SECONDS, ...claims })}`;
  return `${body}.${createSign('RSA-SHA256').update(body).sign(privateKey, 'base64url')}`;
}

const userToken = (user) => sign('at+jwt', { sub: uuid('000000aa', user), aud: ['ltz-api'], sid: randomUUID(), ver: 1,
  roles: ['PLAYER'], amr: ['pwd'], tier: 'FULL', trusted: true });

const serviceScopes = { 'library-service': 'signals:read', 'user-service': 'candidates:read', 'performance-service': 'reference:read' };
const serviceToken = ({ clientId, audience, accountId }) => ({ tokenType: 'Bearer', expiresIn: TOKEN_SECONDS,
  scope: serviceScopes[audience], accessToken: sign('svc+jwt', { sub: `svc:${clientId}`, aud: [audience],
    jti: randomUUID(), scope: serviceScopes[audience], account_id: accountId }) });

const subject = (request) => JSON.parse(Buffer.from(request.headers.authorization.split('.')[1], 'base64url')).sub;
const range = (length, map) => Array.from({ length }, (_, index) => map(index));
const genresOf = (id) => [{ code: GENRES[parseInt(id.slice(-12), 16) % GENRES.length] }];

const discovery = (query) => {
  const offset = Math.max(0, GENRES.indexOf(query.get('genre')));
  return { page: 0, includeAdultApplied: false, items: range(50, (index) => ({ adult: false,
    game: { gameId: gameId(index * GENRES.length + offset), gameType: 'MAIN_GAME', title: `Oyun ${index}` } })) };
};
const metadata = ({ gameIds }) => ({ unavailable: [], items: gameIds.map((id) => ({
  gameId: id, adult: false, visible: true, genres: genresOf(id), systemRequirements: [] })) });
const signals = () => ({ page: 0, size: 50, totalElements: 30, items: range(30, (index) => ({
  gameId: gameId(index), favorite: index % 3 === 0, completed: index % 4 === 0 })) });
const ratings = () => ({ nextCursor: null, truncated: false, items: range(30, (index) => ({
  gameId: gameId(CATALOG_GAMES - 1 - index), rating: 1 + (index % 10) })) });
const events = () => ({ page: 0, hasNext: false, items: range(40, (index) => ({
  id: uuid('000000ee', index), organizerId: uuid('000000aa', OTHER_USERS + index), type: 'TOURNAMENT', gameId: gameId(index),
  platforms: ['PC'], title: `Etkinlik ${index}`, startsAt: new Date(Date.now() + 86_400_000).toISOString(),
  endsAt: new Date(Date.now() + 90_000_000).toISOString(), status: 'PLANNED', capacity: 64, participantCount: index,
  viewerParticipation: null, joinable: true })) });
const blocks = () => ({ nextCursor: null, items: range(5, (index) => ({ blockedUserId: uuid('000000aa', OTHER_USERS + index) })) });

const routes = {
  'GET /bench/health': () => ({ status: 'UP' }),
  'GET /bench/token': ({ query }) => ({ token: userToken(Number(query.get('user'))) }),
  'GET /api/v1/auth/.well-known/jwks.json': () => jwks,
  'GET /api/v1/auth/devices': () => [],
  'POST /internal/v1/service-tokens': ({ body }) => serviceToken(body),
  'GET /api/v1/user/me': ({ request }) => ({ userId: subject(request), favoriteGenres: GENRES,
    favoritePlatforms: ['PC'], playerTypes: ['CASUAL'] }),
  'GET /api/v1/user/me/consents': () => ({ recommendation: true }),
  'GET /api/v1/game/games': ({ query }) => discovery(query),
  'POST /api/v1/game/games/recommendation-metadata/batch': ({ body }) => metadata(body),
  'GET /api/v1/review/ratings/mine': () => ratings(),
  'GET /api/v1/event/events': () => events(),
  'GET /api/v1/social/blocks': () => blocks(),
};

// load.js en çok 40 000 bayt ister; üst sınır tek bir isteğin sahte sunucunun belleğini tüketmesini önler.
const MAX_ECHO_BYTES = 65_536;

// Gateway ölçümü: istenen boyda gövde döner; çerezin Bearer başlığına çevrildiğini de kanıtlar.
function echo(request, query) {
  if (!request.headers.authorization?.startsWith('Bearer ')) return { status: 401, value: {} };
  const size = Number(query.get('bytes') ?? 0);
  if (!Number.isInteger(size) || size < 0 || size > MAX_ECHO_BYTES) return { status: 400, value: {} };
  return { status: 200, value: { subject: subject(request), payload: 'x'.repeat(size) } };
}

async function readJson(request) {
  const chunks = [];
  for await (const chunk of request) chunks.push(chunk);
  return chunks.length ? JSON.parse(Buffer.concat(chunks)) : null;
}

function reply(response, status, value) {
  const body = JSON.stringify(value);
  response.writeHead(status, { 'content-type': 'application/json', 'content-length': Buffer.byteLength(body) }).end(body);
}

createServer(async (request, response) => {
  try {
    const { pathname, searchParams: query } = new URL(request.url, 'http://peers');
    const body = await readJson(request);
    if (pathname === '/api/v1/library/bench') {
      const { status, value } = echo(request, query);
      return reply(response, status, value);
    }
    if (/^\/internal\/v1\/library\/users\/[^/]+\/recommendation-signals$/.test(pathname)) return reply(response, 200, signals());
    const route = routes[`${request.method} ${pathname}`];
    if (!route) {
      console.error(`tanimsiz uc: ${request.method} ${pathname}`);
      return reply(response, 404, {});
    }
    reply(response, 200, route({ request, query, body }));
  } catch (error) {
    console.error(error.message);
    reply(response, 500, {});
  }
}).listen(PORT, '0.0.0.0');
