import crypto from 'node:crypto';
import http from 'node:http';
import { WebSocketServer } from 'ws';

const SERVER_VERSION = '2.0.0';
const PROTOCOL_VERSION = 2;

const PORT = Number.parseInt(process.env.PORT || '8787', 10);
const HOST = process.env.HOST || '0.0.0.0';

function normalizePublicPath(raw) {
  const trimmed = String(raw || '').trim();
  if (!trimmed || trimmed === '/') return '';
  const withLeading = trimmed.startsWith('/') ? trimmed : `/${trimmed}`;
  return withLeading.replace(/\/+$/, '');
}

function normalizePublicUrl(raw) {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return '';
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') return '';
    return parsed.toString().replace(/\/+$/, '');
  } catch {
    return '';
  }
}

const PUBLIC_PATH = normalizePublicPath(process.env.PUBLIC_PATH);
const PUBLIC_URL = normalizePublicUrl(process.env.PUBLIC_URL);
const DOWNLOAD_URL =
  normalizePublicUrl(process.env.DOWNLOAD_URL) ||
  'https://github.com/CleanPipe/CleanPipe/releases';

const MAX_ROOMS = Number.parseInt(process.env.MAX_ROOMS || '500', 10);
const MAX_PARTICIPANTS_PER_ROOM = Number.parseInt(
  process.env.MAX_PARTICIPANTS_PER_ROOM || '24',
  10
);
const MAX_QUEUE_ITEMS = 100;
const MAX_PAYLOAD_BYTES = 48 * 1024;
const HEARTBEAT_INTERVAL_MS = 25_000;
const HOST_RECLAIM_GRACE_MS = 60_000;
const EMPTY_ROOM_TTL_MS = 5 * 60_000;
const RATE_WINDOW_MS = 5_000;
const RATE_MAX_MESSAGES = 40;
const ROOM_CREATE_WINDOW_MS = 10 * 60_000;
const ROOM_CREATE_MAX_PER_IP = Number.parseInt(
  process.env.ROOM_CREATE_MAX_PER_IP || '10',
  10
);

const ROOM_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const ROOM_CODE_LENGTH = 6;
const ROOM_CODE_REGEX = /^[A-Z0-9]{4,10}$/;

const startedAtMs = Date.now();

/** @type {Map<string, Room>} */
const rooms = new Map();
/** @type {Map<string, number[]>} */
const roomCreateRateByIp = new Map();

function logEvent(event, fields = {}) {
  const entry = {
    ts: new Date().toISOString(),
    event,
    ...fields,
  };
  console.log(JSON.stringify(entry));
}

function randomRoomCode() {
  for (let attempt = 0; attempt < 32; attempt++) {
    let code = '';
    for (let i = 0; i < ROOM_CODE_LENGTH; i++) {
      code += ROOM_ALPHABET[crypto.randomInt(ROOM_ALPHABET.length)];
    }
    if (!rooms.has(code)) return code;
  }
  throw new Error('Could not allocate room code');
}

function safeTokenEquals(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string') return false;
  const bufA = Buffer.from(a, 'utf8');
  const bufB = Buffer.from(b, 'utf8');
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function hashRoomPassword(password) {
  const salt = crypto.randomBytes(16).toString('hex');
  const hash = crypto.scryptSync(password, salt, 32).toString('hex');
  return { salt, hash };
}

function verifyRoomPassword(password, record) {
  if (!record) return true;
  if (typeof password !== 'string' || !password) return false;
  const derived = crypto.scryptSync(password, record.salt, 32);
  const expected = Buffer.from(record.hash, 'hex');
  if (derived.length !== expected.length) return false;
  return crypto.timingSafeEqual(derived, expected);
}

function cleanString(value, maxLength, fallback = '') {
  if (typeof value !== 'string') return fallback;
  return value.trim().slice(0, maxLength);
}

function cleanHttpUrl(value) {
  if (typeof value !== 'string') return null;
  const trimmed = value.trim();
  if (!trimmed || trimmed.length > 1024) return null;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') return null;
    return parsed.toString();
  } catch {
    return null;
  }
}

function sanitizeQueueItem(raw, fallbackAddedBy = '') {
  if (!raw || typeof raw !== 'object') return null;
  const url = cleanHttpUrl(raw.url);
  if (!url) return null;
  const serviceId = Number.isInteger(raw.serviceId) ? raw.serviceId : 0;
  const durationSeconds = Number.isFinite(raw.durationSeconds)
    ? Math.max(-1, Math.min(86_400, Math.trunc(raw.durationSeconds)))
    : -1;
  const addedBy = cleanString(raw.addedBy, 32) || cleanString(fallbackAddedBy, 32);
  return {
    serviceId,
    url,
    title: cleanString(raw.title, 200),
    uploader: cleanString(raw.uploader, 120),
    uploaderUrl: cleanHttpUrl(raw.uploaderUrl),
    thumbnailUrl: cleanHttpUrl(raw.thumbnailUrl),
    durationSeconds,
    addedBy,
  };
}

function sanitizePlaybackState(raw, fallback = null, actorName = '') {
  const base = fallback || {
    queue: [],
    queueIndex: 0,
    playing: false,
    positionMs: 0,
    speed: 1.0,
    queueTitle: '',
    updatedAtServerMs: Date.now(),
    version: 1,
  };
  if (!raw || typeof raw !== 'object') return base;

  const prevAddedBy = new Map();
  for (const prev of base.queue || []) {
    if (prev && prev.url && prev.addedBy) {
      prevAddedBy.set(prev.url, prev.addedBy);
    }
  }

  const seenUrls = new Set();
  const queue = [];
  if (Array.isArray(raw.queue)) {
    for (const entry of raw.queue) {
      if (queue.length >= MAX_QUEUE_ITEMS) break;
      const existingOwner = entry && typeof entry.url === 'string' ? prevAddedBy.get(entry.url.trim()) : '';
      const item = sanitizeQueueItem(entry, existingOwner || actorName);
      if (item && !seenUrls.has(item.url)) {
        seenUrls.add(item.url);
        queue.push(item);
      }
    }
  } else {
    queue.push(...base.queue);
  }

  const rawIndex = Number.isInteger(raw.queueIndex) ? raw.queueIndex : base.queueIndex;
  const queueIndex = queue.length > 0 ? Math.max(0, Math.min(queue.length - 1, rawIndex)) : 0;
  const playing = typeof raw.playing === 'boolean' ? raw.playing : base.playing;
  const positionMs = Number.isFinite(raw.positionMs)
    ? Math.max(0, Math.min(86_400_000, Math.trunc(raw.positionMs)))
    : base.positionMs;
  const speed = Number.isFinite(raw.speed)
    ? Math.max(0.25, Math.min(4.0, Number(raw.speed)))
    : base.speed;
  const queueTitle =
    typeof raw.queueTitle === 'string'
      ? cleanString(raw.queueTitle, 120)
      : base.queueTitle;

  return {
    queue,
    queueIndex,
    playing,
    positionMs,
    speed,
    queueTitle,
    updatedAtServerMs: Date.now(),
    version: (base.version || 0) + 1,
  };
}

function getClientIp(req) {
  const forwarded = req.headers['x-forwarded-for'];
  if (typeof forwarded === 'string' && forwarded.trim()) {
    return forwarded.split(',')[0].trim().slice(0, 64);
  }
  return (req.socket?.remoteAddress || 'unknown').slice(0, 64);
}

function checkRoomCreateRateLimit(ip) {
  const now = Date.now();
  const prev = roomCreateRateByIp.get(ip) || [];
  const recent = prev.filter((t) => now - t < ROOM_CREATE_WINDOW_MS);
  if (recent.length >= ROOM_CREATE_MAX_PER_IP) {
    roomCreateRateByIp.set(ip, recent);
    return false;
  }
  recent.push(now);
  roomCreateRateByIp.set(ip, recent);
  return true;
}

function buildPublicBaseUrl(req) {
  if (PUBLIC_URL) return PUBLIC_URL;
  const proto =
    req?.headers?.['x-forwarded-proto'] === 'https' || req?.socket?.encrypted ? 'https' : 'http';
  const rawHost = cleanString(req?.headers?.host || `localhost:${PORT}`, 200);
  // Strip any invalid characters from host header before embedding in URLs
  const safeHost = rawHost.replace(/[^A-Za-z0-9.\-:\[\]]/g, '') || `localhost:${PORT}`;
  return `${proto}://${safeHost}${PUBLIC_PATH}`;
}

function buildInviteUrl(baseUrl, code) {
  const base = (baseUrl || PUBLIC_URL || '').replace(/\/+$/, '');
  if (!base) return '';
  return `${base}/join/${encodeURIComponent(code)}`;
}

function serializeParticipants(room) {
  const list = [];
  for (const member of room.clients.values()) {
    list.push({
      id: member.id,
      name: member.name,
      isHost: member.id === room.hostId,
    });
  }
  return list;
}

function serializeRoom(room, inviteBaseUrl = '') {
  return {
    code: room.code,
    guestsCanControl: room.guestsCanControl,
    passwordProtected: Boolean(room.passwordRecord),
    maxParticipants: MAX_PARTICIPANTS_PER_ROOM,
    inviteUrl: buildInviteUrl(inviteBaseUrl || PUBLIC_URL, room.code) || undefined,
    participants: serializeParticipants(room),
    state: room.state,
    serverTime: Date.now(),
  };
}

function sendJson(ws, payload) {
  if (ws.readyState === ws.OPEN) {
    ws.send(JSON.stringify(payload));
  }
}

function broadcast(room, payload, excludeClientId = null) {
  const encoded = JSON.stringify(payload);
  for (const member of room.clients.values()) {
    if (excludeClientId && member.id === excludeClientId) continue;
    if (member.ws.readyState === member.ws.OPEN) {
      member.ws.send(encoded);
    }
  }
}

function getTotalClients() {
  let total = 0;
  for (const room of rooms.values()) total += room.clients.size;
  return total;
}

function removeClientFromRoom(client, { endIfHost = false, reason = 'left' } = {}) {
  const room = client.roomCode ? rooms.get(client.roomCode) : null;
  const code = client.roomCode;
  client.roomCode = null;
  if (!room) return;

  room.clients.delete(client.id);
  logEvent('room_leave', {
    roomCode: code,
    reason,
    wasHost: client.id === room.hostId,
    remaining: room.clients.size,
  });

  if (endIfHost && client.id === room.hostId) {
    if (room.hostGraceTimer) {
      clearTimeout(room.hostGraceTimer);
      room.hostGraceTimer = null;
    }
    if (room.emptyTimer) {
      clearTimeout(room.emptyTimer);
      room.emptyTimer = null;
    }
    broadcast(room, { type: 'room_ended', reason: 'host_ended' });
    for (const member of room.clients.values()) {
      member.roomCode = null;
    }
    rooms.delete(room.code);
    logEvent('room_ended', { roomCode: code, reason: 'host_ended' });
    return;
  }

  if (room.clients.size === 0) {
    room.emptyTimer = setTimeout(() => {
      if (room.clients.size === 0) {
        rooms.delete(room.code);
        logEvent('room_expired', { roomCode: room.code });
      }
    }, EMPTY_ROOM_TTL_MS);
    return;
  }

  if (client.id === room.hostId) {
    // Allow brief host reconnect grace before promoting the next listener.
    room.hostGraceTimer = setTimeout(() => {
      room.hostGraceTimer = null;
      if (!rooms.has(room.code)) return;
      if (!room.clients.has(room.hostId)) {
        const nextHost = room.clients.values().next().value;
        if (nextHost) {
          room.hostId = nextHost.id;
          room.hostToken = crypto.randomBytes(24).toString('base64url');
          sendJson(nextHost.ws, {
            type: 'host_promoted',
            hostToken: room.hostToken,
          });
          broadcast(room, {
            type: 'presence',
            event: 'host_promoted',
            actorName: nextHost.name,
            participants: serializeParticipants(room),
          });
          logEvent('host_promoted', { roomCode: room.code });
        }
      }
    }, HOST_RECLAIM_GRACE_MS);
  }

  broadcast(room, {
    type: 'presence',
    event: reason === 'kicked' ? 'kicked' : 'left',
    actorName: client.name,
    participants: serializeParticipants(room),
  });
}

function escapeHtml(text) {
  return String(text)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function stripPublicPath(pathname) {
  if (!PUBLIC_PATH) return pathname;
  if (pathname === PUBLIC_PATH) return '/';
  if (pathname.startsWith(`${PUBLIC_PATH}/`)) {
    return pathname.slice(PUBLIC_PATH.length) || '/';
  }
  return null;
}

const server = http.createServer((req, res) => {
  const parsedUrl = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
  const routePath = stripPublicPath(parsedUrl.pathname);

  if (routePath === null) {
    res.writeHead(404, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify({ error: 'not_found', expectedPrefix: PUBLIC_PATH }));
    return;
  }

  if (req.method === 'GET' && routePath === '/healthz') {
    res.writeHead(200, {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
    });
    res.end(
      JSON.stringify({
        ok: true,
        rooms: rooms.size,
        clients: getTotalClients(),
        version: SERVER_VERSION,
        protocolVersion: PROTOCOL_VERSION,
      })
    );
    return;
  }

  if (req.method === 'GET' && routePath === '/stats') {
    res.writeHead(200, {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
    });
    res.end(
      JSON.stringify({
        ok: true,
        rooms: rooms.size,
        clients: getTotalClients(),
        maxRooms: MAX_ROOMS,
        maxParticipantsPerRoom: MAX_PARTICIPANTS_PER_ROOM,
        uptimeSeconds: Math.floor((Date.now() - startedAtMs) / 1000),
        version: SERVER_VERSION,
        protocolVersion: PROTOCOL_VERSION,
        publicPath: PUBLIC_PATH || '/',
      })
    );
    return;
  }

  const joinMatch = req.method === 'GET' && routePath.match(/^\/join\/([A-Za-z0-9]{4,10})$/);
  if (joinMatch) {
    const code = joinMatch[1].toUpperCase();
    const baseUrl = buildPublicBaseUrl(req);
    const canonicalUrl = buildInviteUrl(baseUrl, code);
    const deepLink = `cleanpipe://jam?server=${encodeURIComponent(baseUrl)}&code=${encodeURIComponent(code)}`;
    const activeRoom = rooms.get(code);
    const listenerCount = activeRoom ? activeRoom.clients.size : 0;
    const nowPlayingTitle = activeRoom?.state?.queue?.[activeRoom.state.queueIndex]?.title || '';
    const ogDescription = activeRoom
      ? listenerCount === 1
        ? `Join live listening room ${code} (1 listening${nowPlayingTitle ? ` · ${nowPlayingTitle}` : ''}) in CleanPipe Play Mode.`
        : `Join live listening room ${code} (${listenerCount} listening${nowPlayingTitle ? ` · ${nowPlayingTitle}` : ''}) in CleanPipe Play Mode.`
      : `Join CleanPipe Live Jam room ${code} and listen together in real time.`;
    const statusChip = activeRoom
      ? `<div class="status live"><span class="dot"></span>${listenerCount} listening${activeRoom.passwordRecord ? ' · Password required' : ''}</div>`
      : `<div class="status idle">Room code ready · Open in CleanPipe</div>`;

    res.writeHead(200, {
      'Content-Type': 'text/html; charset=utf-8',
      'Content-Security-Policy':
        "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'",
      'X-Content-Type-Options': 'nosniff',
      'Referrer-Policy': 'no-referrer',
    });
    res.end(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>CleanPipe Live Jam · ${escapeHtml(code)}</title>
  <meta name="description" content="${escapeHtml(ogDescription)}" />
  <meta property="og:type" content="website" />
  <meta property="og:site_name" content="CleanPipe Live Jam" />
  <meta property="og:title" content="Join Live Jam · ${escapeHtml(code)}" />
  <meta property="og:description" content="${escapeHtml(ogDescription)}" />
  <meta property="og:url" content="${escapeHtml(canonicalUrl)}" />
  <meta name="twitter:card" content="summary" />
  <meta name="twitter:title" content="Join Live Jam · ${escapeHtml(code)}" />
  <meta name="twitter:description" content="${escapeHtml(ogDescription)}" />
  <meta name="theme-color" content="#121212" />
  <style>
    *{box-sizing:border-box}
    body{margin:0;min-height:100vh;display:grid;place-items:center;background:radial-gradient(circle at top,#143a24 0%,#121212 55%);color:#f5f5f7;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;padding:24px}
    .card{max-width:400px;width:100%;background:#1a1b20;border-radius:24px;padding:30px 26px;text-align:center;box-shadow:0 24px 60px rgba(0,0,0,.55)}
    .status{display:inline-flex;align-items:center;gap:8px;padding:6px 12px;border-radius:999px;font-size:12px;font-weight:600;margin-bottom:14px}
    .status.live{background:rgba(30,215,96,.16);color:#1ed760}
    .status.idle{background:rgba(255,255,255,.08);color:#b3b3b3}
    .dot{width:8px;height:8px;border-radius:50%;background:#1ed760;display:inline-block}
    h1{margin:0 0 8px;font-size:24px;font-weight:800;letter-spacing:-0.02em}
    .code{display:inline-block;margin:16px 0 8px;padding:12px 22px;border-radius:16px;background:rgba(255,255,255,.07);font-size:30px;font-weight:800;letter-spacing:5px;font-family:ui-monospace,SFMono-Regular,Menlo,monospace}
    .now{color:#d2d6dc;font-size:13px;margin:4px 0 12px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
    a.btn{display:block;width:100%;margin-top:14px;padding:14px 22px;border-radius:999px;background:#1ed760;color:#06120a;font-weight:800;font-size:15px;text-decoration:none}
    a.btn-secondary{display:inline-block;margin-top:10px;padding:10px 18px;border-radius:999px;background:rgba(255,255,255,.09);color:#f5f5f7;font-weight:600;font-size:13px;text-decoration:none}
    p{color:#a1a7b3;font-size:14px;line-height:1.5;margin:8px 0}
    .divider{height:1px;background:rgba(255,255,255,.08);margin:20px 0 14px}
    .small{font-size:12.5px;color:#8e94a0}
  </style>
</head>
<body>
  <div class="card">
    ${statusChip}
    <h1>CleanPipe Live Jam</h1>
    <p>Listen together in real time in CleanPipe Play Mode.</p>
    <div class="code">${escapeHtml(code)}</div>
    ${nowPlayingTitle ? `<div class="now">Now playing: ${escapeHtml(nowPlayingTitle)}</div>` : ''}
    <a class="btn" href="${escapeHtml(deepLink)}">Open in CleanPipe</a>
    <p class="small" style="margin-top:14px">Or open Play Mode → <strong>Jam</strong> → <strong>Join</strong> and enter the code above.</p>
    <div class="divider"></div>
    <p class="small">Don't have the app?</p>
    <a class="btn-secondary" href="${escapeHtml(DOWNLOAD_URL)}" rel="noopener noreferrer">Download CleanPipe</a>
  </div>
</body>
</html>`);
    return;
  }

  res.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8' });
  res.end(
    `CleanPipe Live Jam Server v${SERVER_VERSION} (protocol v${PROTOCOL_VERSION}) · WebSocket at ${PUBLIC_PATH}/ws\n`
  );
});

const wsPath = `${PUBLIC_PATH}/ws`;
const wss = new WebSocketServer({
  server,
  path: wsPath,
  maxPayload: MAX_PAYLOAD_BYTES,
});

function checkProtocolVersion(ws, msg, roomCode = null) {
  if (msg.protocolVersion === undefined || msg.protocolVersion === null) {
    // Allow legacy v1 clients gracefully unless explicitly mismatched.
    return true;
  }
  const clientProto = Number(msg.protocolVersion);
  if (!Number.isInteger(clientProto) || clientProto !== PROTOCOL_VERSION) {
    logEvent('protocol_mismatch', {
      roomCode,
      clientProtocol: clientProto,
      serverProtocol: PROTOCOL_VERSION,
    });
    sendJson(ws, {
      type: 'error',
      code: 'protocol_mismatch',
      serverProtocolVersion: PROTOCOL_VERSION,
      message: `Protocol mismatch (server v${PROTOCOL_VERSION}) — update CleanPipe or the Jam server`,
    });
    return false;
  }
  return true;
}

wss.on('connection', (ws, req) => {
  const clientIp = getClientIp(req);
  const inviteBaseUrl = buildPublicBaseUrl(req);
  const client = {
    id: crypto.randomUUID(),
    ws,
    ip: clientIp,
    inviteBaseUrl,
    name: 'Listener',
    roomCode: null,
    isAlive: true,
    rateTimestamps: [],
  };

  ws.on('pong', () => {
    client.isAlive = true;
  });

  ws.on('message', (rawBuffer) => {
    const now = Date.now();
    client.rateTimestamps = client.rateTimestamps.filter((t) => now - t < RATE_WINDOW_MS);
    if (client.rateTimestamps.length >= RATE_MAX_MESSAGES) {
      sendJson(ws, { type: 'error', code: 'rate_limited', message: 'Too many updates — slow down a moment' });
      return;
    }
    client.rateTimestamps.push(now);

    let msg;
    try {
      msg = JSON.parse(rawBuffer.toString('utf8'));
    } catch {
      sendJson(ws, { type: 'error', code: 'invalid_json', message: 'Malformed message' });
      return;
    }
    if (!msg || typeof msg !== 'object' || typeof msg.type !== 'string') return;

    switch (msg.type) {
      case 'ping': {
        sendJson(ws, {
          type: 'pong',
          clientTime: Number.isFinite(msg.clientTime) ? msg.clientTime : 0,
          serverTime: Date.now(),
        });
        break;
      }

      case 'create': {
        if (!checkProtocolVersion(ws, msg)) return;
        if (!checkRoomCreateRateLimit(client.ip)) {
          logEvent('room_create_rate_limited', { roomCode: null });
          sendJson(ws, {
            type: 'error',
            code: 'rate_limited',
            message: 'Too many rooms created recently — please wait a few minutes',
          });
          return;
        }
        removeClientFromRoom(client);
        if (rooms.size >= MAX_ROOMS) {
          logEvent('room_create_failed', { reason: 'server_full', rooms: rooms.size });
          sendJson(ws, { type: 'error', code: 'server_full', message: 'Server room limit reached' });
          return;
        }
        client.name = cleanString(msg.displayName, 32, 'Host') || 'Host';
        const rawPassword = cleanString(msg.password, 64);
        const passwordRecord = rawPassword ? hashRoomPassword(rawPassword) : null;
        const code = randomRoomCode();
        const hostToken = crypto.randomBytes(24).toString('base64url');
        const room = {
          code,
          hostId: client.id,
          hostToken,
          passwordRecord,
          guestsCanControl: Boolean(msg.guestsCanControl),
          clients: new Map([[client.id, client]]),
          state: sanitizePlaybackState(msg.state, null, client.name),
          hostGraceTimer: null,
          emptyTimer: null,
        };
        rooms.set(code, room);
        client.roomCode = code;

        logEvent('room_created', {
          roomCode: code,
          guestsCanControl: room.guestsCanControl,
          passwordProtected: Boolean(passwordRecord),
          rooms: rooms.size,
        });

        sendJson(ws, {
          type: 'joined',
          protocolVersion: PROTOCOL_VERSION,
          serverVersion: SERVER_VERSION,
          clientId: client.id,
          isHost: true,
          hostToken,
          room: serializeRoom(room, client.inviteBaseUrl),
        });
        break;
      }

      case 'join': {
        const requestedCode = cleanString(msg.roomCode, 12).toUpperCase();
        if (!checkProtocolVersion(ws, msg, requestedCode)) return;
        if (!ROOM_CODE_REGEX.test(requestedCode)) {
          logEvent('room_join_failed', { roomCode: requestedCode, reason: 'invalid_code' });
          sendJson(ws, { type: 'error', code: 'invalid_code', message: 'Invalid room code' });
          return;
        }
        const room = rooms.get(requestedCode);
        if (!room) {
          logEvent('room_join_failed', { roomCode: requestedCode, reason: 'room_not_found' });
          sendJson(ws, {
            type: 'error',
            code: 'room_not_found',
            message: `Room ${requestedCode} wasn't found — check the code or ask the host to start a new Jam`,
          });
          return;
        }

        const reclaimedHost =
          typeof msg.hostToken === 'string' && safeTokenEquals(msg.hostToken, room.hostToken);

        if (!reclaimedHost && room.passwordRecord) {
          const suppliedPassword = cleanString(msg.password, 64);
          if (!suppliedPassword) {
            logEvent('room_join_failed', { roomCode: requestedCode, reason: 'password_required' });
            sendJson(ws, {
              type: 'error',
              code: 'password_required',
              message: `Room ${requestedCode} requires a password`,
            });
            return;
          }
          if (!verifyRoomPassword(suppliedPassword, room.passwordRecord)) {
            logEvent('room_join_failed', { roomCode: requestedCode, reason: 'wrong_password' });
            sendJson(ws, {
              type: 'error',
              code: 'wrong_password',
              message: 'Incorrect room password',
            });
            return;
          }
        }

        if (!reclaimedHost && room.clients.size >= MAX_PARTICIPANTS_PER_ROOM) {
          logEvent('room_join_failed', {
            roomCode: requestedCode,
            reason: 'room_full',
            capacity: MAX_PARTICIPANTS_PER_ROOM,
          });
          sendJson(ws, {
            type: 'error',
            code: 'room_full',
            maxParticipants: MAX_PARTICIPANTS_PER_ROOM,
            message: `Room ${requestedCode} is full (${MAX_PARTICIPANTS_PER_ROOM}/${MAX_PARTICIPANTS_PER_ROOM} listeners)`,
          });
          return;
        }

        removeClientFromRoom(client);
        if (room.emptyTimer) {
          clearTimeout(room.emptyTimer);
          room.emptyTimer = null;
        }

        client.name = cleanString(msg.displayName, 32, 'Listener') || 'Listener';
        client.roomCode = room.code;

        if (reclaimedHost) {
          if (room.hostGraceTimer) {
            clearTimeout(room.hostGraceTimer);
            room.hostGraceTimer = null;
          }
          room.hostId = client.id;
        }

        room.clients.set(client.id, client);

        logEvent('room_joined', {
          roomCode: room.code,
          reclaimedHost,
          participants: room.clients.size,
        });

        sendJson(ws, {
          type: 'joined',
          protocolVersion: PROTOCOL_VERSION,
          serverVersion: SERVER_VERSION,
          clientId: client.id,
          isHost: client.id === room.hostId,
          hostToken: client.id === room.hostId ? room.hostToken : undefined,
          room: serializeRoom(room, client.inviteBaseUrl),
        });
        broadcast(
          room,
          {
            type: 'presence',
            event: 'joined',
            actorName: client.name,
            participants: serializeParticipants(room),
          },
          client.id
        );
        break;
      }

      case 'update_state': {
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (!room) return;
        const isHost = client.id === room.hostId;
        if (!isHost && !room.guestsCanControl) {
          sendJson(ws, { type: 'error', code: 'forbidden', message: 'Only the host can control playback' });
          return;
        }
        room.state = sanitizePlaybackState(msg.state, room.state, client.name);
        broadcast(
          room,
          {
            type: 'state',
            actorId: client.id,
            actorName: client.name,
            state: room.state,
            serverTime: Date.now(),
          },
          client.id
        );
        break;
      }

      case 'enqueue': {
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (!room) return;
        const isHost = client.id === room.hostId;
        if (!isHost && !room.guestsCanControl) {
          sendJson(ws, { type: 'error', code: 'forbidden', message: 'Guests cannot edit the queue' });
          return;
        }
        const incoming = Array.isArray(msg.items) ? msg.items : [];
        const existingUrls = new Set(room.state.queue.map((item) => item.url));
        const additions = [];
        for (const rawItem of incoming) {
          if (room.state.queue.length + additions.length >= MAX_QUEUE_ITEMS) break;
          const item = sanitizeQueueItem(rawItem, client.name);
          if (item && !existingUrls.has(item.url)) {
            existingUrls.add(item.url);
            additions.push(item);
          }
        }
        if (additions.length === 0) return;

        room.state = {
          ...room.state,
          queue: [...room.state.queue, ...additions],
          updatedAtServerMs: Date.now(),
          version: room.state.version + 1,
        };
        broadcast(room, {
          type: 'state',
          actorId: client.id,
          actorName: client.name,
          state: room.state,
          serverTime: Date.now(),
        });
        break;
      }

      case 'reorder_queue': {
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (!room) return;
        const isHost = client.id === room.hostId;
        if (!isHost && !room.guestsCanControl) {
          sendJson(ws, { type: 'error', code: 'forbidden', message: 'Only the host can reorder the queue' });
          return;
        }
        const fromIndex = Number.isInteger(msg.fromIndex) ? msg.fromIndex : -1;
        const toIndex = Number.isInteger(msg.toIndex) ? msg.toIndex : -1;
        const queue = [...room.state.queue];
        if (
          fromIndex < 0 ||
          fromIndex >= queue.length ||
          toIndex < 0 ||
          toIndex >= queue.length ||
          fromIndex === toIndex
        ) {
          return;
        }
        const [moved] = queue.splice(fromIndex, 1);
        queue.splice(toIndex, 0, moved);
        let nextIndex = room.state.queueIndex;
        if (fromIndex === nextIndex) {
          nextIndex = toIndex;
        } else if (fromIndex < nextIndex && toIndex >= nextIndex) {
          nextIndex -= 1;
        } else if (fromIndex > nextIndex && toIndex <= nextIndex) {
          nextIndex += 1;
        }
        room.state = {
          ...room.state,
          queue,
          queueIndex: Math.max(0, Math.min(queue.length - 1, nextIndex)),
          updatedAtServerMs: Date.now(),
          version: room.state.version + 1,
        };
        broadcast(room, {
          type: 'state',
          actorId: client.id,
          actorName: client.name,
          state: room.state,
          serverTime: Date.now(),
        });
        break;
      }

      case 'kick': {
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (!room || client.id !== room.hostId) {
          sendJson(ws, { type: 'error', code: 'forbidden', message: 'Host only' });
          return;
        }
        const targetId = cleanString(msg.targetId, 80);
        if (!targetId || targetId === room.hostId) return;
        const target = room.clients.get(targetId);
        if (!target) return;
        sendJson(target.ws, {
          type: 'kicked',
          message: 'The host removed you from this Live Jam',
        });
        removeClientFromRoom(target, { endIfHost: false, reason: 'kicked' });
        try {
          target.ws.close(4003, 'kicked');
        } catch {
          // ignore close errors
        }
        break;
      }

      case 'set_permissions': {
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (!room || client.id !== room.hostId) {
          sendJson(ws, { type: 'error', code: 'forbidden', message: 'Host only' });
          return;
        }
        room.guestsCanControl = Boolean(msg.guestsCanControl);
        broadcast(room, {
          type: 'settings',
          guestsCanControl: room.guestsCanControl,
        });
        break;
      }

      case 'leave': {
        removeClientFromRoom(client, { endIfHost: false, reason: 'left' });
        break;
      }

      case 'end': {
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (room && client.id === room.hostId) {
          removeClientFromRoom(client, { endIfHost: true, reason: 'host_ended' });
        } else {
          removeClientFromRoom(client, { endIfHost: false, reason: 'left' });
        }
        break;
      }

      default:
        break;
    }
  });

  ws.on('close', () => {
    removeClientFromRoom(client, { endIfHost: false, reason: 'disconnected' });
  });

  ws.on('error', () => {
    removeClientFromRoom(client, { endIfHost: false, reason: 'socket_error' });
  });
});

const heartbeat = setInterval(() => {
  for (const ws of wss.clients) {
    if (ws.readyState !== ws.OPEN) continue;
    ws.ping();
  }
}, HEARTBEAT_INTERVAL_MS);

// Periodically prune stale IP creation rate windows
const rateCleanup = setInterval(() => {
  const now = Date.now();
  for (const [ip, timestamps] of roomCreateRateByIp.entries()) {
    const recent = timestamps.filter((t) => now - t < ROOM_CREATE_WINDOW_MS);
    if (recent.length === 0) roomCreateRateByIp.delete(ip);
    else roomCreateRateByIp.set(ip, recent);
  }
}, 60_000);

wss.on('close', () => {
  clearInterval(heartbeat);
  clearInterval(rateCleanup);
});

let shuttingDown = false;
function gracefulShutdown(signal) {
  if (shuttingDown) return;
  shuttingDown = true;
  logEvent('server_shutdown_started', {
    signal,
    rooms: rooms.size,
    clients: getTotalClients(),
  });

  const payload = JSON.stringify({
    type: 'server_restarting',
    message: 'Jam server is restarting — reconnecting shortly',
  });
  for (const ws of wss.clients) {
    try {
      if (ws.readyState === ws.OPEN) {
        ws.send(payload);
        ws.close(1012, 'server_restarting');
      }
    } catch {
      // ignore individual client close failures
    }
  }

  clearInterval(heartbeat);
  clearInterval(rateCleanup);

  const forceTimer = setTimeout(() => {
    logEvent('server_shutdown_forced', { signal });
    process.exit(0);
  }, 4_000);
  forceTimer.unref();

  wss.close(() => {
    server.close(() => {
      logEvent('server_shutdown_complete', { signal });
      process.exit(0);
    });
  });
}

process.on('SIGTERM', () => gracefulShutdown('SIGTERM'));
process.on('SIGINT', () => gracefulShutdown('SIGINT'));

server.listen(PORT, HOST, () => {
  logEvent('server_started', {
    host: HOST,
    port: PORT,
    wsPath,
    publicPath: PUBLIC_PATH || '/',
    publicUrl: PUBLIC_URL || null,
    version: SERVER_VERSION,
    protocolVersion: PROTOCOL_VERSION,
  });
});
