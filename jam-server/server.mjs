import crypto from 'node:crypto';
import http from 'node:http';
import { WebSocketServer } from 'ws';

const PORT = Number.parseInt(process.env.PORT || '8787', 10);
const HOST = process.env.HOST || '0.0.0.0';

const MAX_ROOMS = 500;
const MAX_PARTICIPANTS_PER_ROOM = 24;
const MAX_QUEUE_ITEMS = 100;
const MAX_PAYLOAD_BYTES = 32 * 1024;
const HEARTBEAT_INTERVAL_MS = 25_000;
const HOST_RECLAIM_GRACE_MS = 60_000;
const EMPTY_ROOM_TTL_MS = 5 * 60_000;
const RATE_WINDOW_MS = 5_000;
const RATE_MAX_MESSAGES = 40;

const ROOM_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const ROOM_CODE_LENGTH = 6;
const ROOM_CODE_REGEX = /^[A-Z0-9]{4,10}$/;

/** @type {Map<string, Room>} */
const rooms = new Map();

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

function sanitizeQueueItem(raw) {
  if (!raw || typeof raw !== 'object') return null;
  const url = cleanHttpUrl(raw.url);
  if (!url) return null;
  const serviceId = Number.isInteger(raw.serviceId) ? raw.serviceId : 0;
  const durationSeconds = Number.isFinite(raw.durationSeconds)
    ? Math.max(-1, Math.min(86_400, Math.trunc(raw.durationSeconds)))
    : -1;
  return {
    serviceId,
    url,
    title: cleanString(raw.title, 200),
    uploader: cleanString(raw.uploader, 120),
    uploaderUrl: cleanHttpUrl(raw.uploaderUrl),
    thumbnailUrl: cleanHttpUrl(raw.thumbnailUrl),
    durationSeconds,
  };
}

function sanitizePlaybackState(raw, fallback = null) {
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

  const seenUrls = new Set();
  const queue = [];
  if (Array.isArray(raw.queue)) {
    for (const entry of raw.queue) {
      if (queue.length >= MAX_QUEUE_ITEMS) break;
      const item = sanitizeQueueItem(entry);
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

function serializeRoom(room) {
  return {
    code: room.code,
    guestsCanControl: room.guestsCanControl,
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

function removeClientFromRoom(client, { endIfHost = false } = {}) {
  const room = client.roomCode ? rooms.get(client.roomCode) : null;
  client.roomCode = null;
  if (!room) return;

  room.clients.delete(client.id);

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
    return;
  }

  if (room.clients.size === 0) {
    room.emptyTimer = setTimeout(() => {
      if (room.clients.size === 0) {
        rooms.delete(room.code);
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
            participants: serializeParticipants(room),
          });
        }
      }
    }, HOST_RECLAIM_GRACE_MS);
  }

  broadcast(room, {
    type: 'presence',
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

const server = http.createServer((req, res) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);

  if (req.method === 'GET' && url.pathname === '/healthz') {
    let totalClients = 0;
    for (const room of rooms.values()) totalClients += room.clients.size;
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify({ ok: true, rooms: rooms.size, clients: totalClients }));
    return;
  }

  const joinMatch = req.method === 'GET' && url.pathname.match(/^\/join\/([A-Za-z0-9]{4,10})$/);
  if (joinMatch) {
    const code = joinMatch[1].toUpperCase();
    const proto =
      req.headers['x-forwarded-proto'] === 'https' || req.socket.encrypted ? 'https' : 'http';
    const hostHeader = cleanString(req.headers.host || 'localhost', 200);
    const origin = `${proto}://${hostHeader}`;
    const deepLink = `cleanpipe://jam?server=${encodeURIComponent(origin)}&code=${encodeURIComponent(code)}`;

    res.writeHead(200, {
      'Content-Type': 'text/html; charset=utf-8',
      'Content-Security-Policy': "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'",
      'X-Content-Type-Options': 'nosniff',
    });
    res.end(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>CleanPipe Live Jam · ${escapeHtml(code)}</title>
  <style>
    body{margin:0;min-height:100vh;display:grid;place-items:center;background:#0b0c10;color:#f5f5f7;font-family:system-ui,-apple-system,sans-serif;padding:24px}
    .card{max-width:380px;width:100%;background:#151821;border:1px solid rgba(255,255,255,.1);border-radius:20px;padding:28px;text-align:center}
    .code{display:inline-block;margin:16px 0;padding:10px 18px;border-radius:12px;background:rgba(255,255,255,.07);font-size:28px;font-weight:700;letter-spacing:4px;font-family:ui-monospace,monospace}
    a.btn{display:inline-block;margin-top:12px;padding:13px 22px;border-radius:999px;background:#1db954;color:#08120a;font-weight:700;text-decoration:none}
    p{color:#a1a7b3;font-size:14px;line-height:1.5}
  </style>
</head>
<body>
  <div class="card">
    <h1 style="margin:0 0 8px;font-size:22px">CleanPipe Live Jam</h1>
    <p>Join this live listening room in CleanPipe Play Mode.</p>
    <div class="code">${escapeHtml(code)}</div>
    <div><a class="btn" href="${escapeHtml(deepLink)}">Open in CleanPipe</a></div>
    <p style="margin-top:18px">Or open Play Mode → <strong>Jam</strong> → <strong>Join</strong> and enter the code above.</p>
  </div>
</body>
</html>`);
    return;
  }

  res.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8' });
  res.end('CleanPipe Live Jam Server · WebSocket endpoint at /ws\n');
});

const wss = new WebSocketServer({
  server,
  path: '/ws',
  maxPayload: MAX_PAYLOAD_BYTES,
});

wss.on('connection', (ws) => {
  const client = {
    id: crypto.randomUUID(),
    ws,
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
      sendJson(ws, { type: 'error', code: 'rate_limited', message: 'Too many updates' });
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
        removeClientFromRoom(client);
        if (rooms.size >= MAX_ROOMS) {
          sendJson(ws, { type: 'error', code: 'server_full', message: 'Server room limit reached' });
          return;
        }
        client.name = cleanString(msg.displayName, 32, 'Host') || 'Host';
        const code = randomRoomCode();
        const hostToken = crypto.randomBytes(24).toString('base64url');
        const room = {
          code,
          hostId: client.id,
          hostToken,
          guestsCanControl: Boolean(msg.guestsCanControl),
          clients: new Map([[client.id, client]]),
          state: sanitizePlaybackState(msg.state),
          hostGraceTimer: null,
          emptyTimer: null,
        };
        rooms.set(code, room);
        client.roomCode = code;

        sendJson(ws, {
          type: 'joined',
          clientId: client.id,
          isHost: true,
          hostToken,
          room: serializeRoom(room),
        });
        break;
      }

      case 'join': {
        const requestedCode = cleanString(msg.roomCode, 12).toUpperCase();
        if (!ROOM_CODE_REGEX.test(requestedCode)) {
          sendJson(ws, { type: 'error', code: 'invalid_code', message: 'Invalid room code' });
          return;
        }
        const room = rooms.get(requestedCode);
        if (!room) {
          sendJson(ws, { type: 'error', code: 'room_not_found', message: 'Jam room not found' });
          return;
        }
        if (room.clients.size >= MAX_PARTICIPANTS_PER_ROOM) {
          sendJson(ws, { type: 'error', code: 'room_full', message: 'This Jam room is full' });
          return;
        }

        removeClientFromRoom(client);
        if (room.emptyTimer) {
          clearTimeout(room.emptyTimer);
          room.emptyTimer = null;
        }

        client.name = cleanString(msg.displayName, 32, 'Listener') || 'Listener';
        client.roomCode = room.code;

        const reclaimedHost =
          typeof msg.hostToken === 'string' && safeTokenEquals(msg.hostToken, room.hostToken);
        if (reclaimedHost) {
          if (room.hostGraceTimer) {
            clearTimeout(room.hostGraceTimer);
            room.hostGraceTimer = null;
          }
          room.hostId = client.id;
        }

        room.clients.set(client.id, client);

        sendJson(ws, {
          type: 'joined',
          clientId: client.id,
          isHost: client.id === room.hostId,
          hostToken: client.id === room.hostId ? room.hostToken : undefined,
          room: serializeRoom(room),
        });
        broadcast(
          room,
          {
            type: 'presence',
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
        room.state = sanitizePlaybackState(msg.state, room.state);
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
          const item = sanitizeQueueItem(rawItem);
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
        removeClientFromRoom(client, { endIfHost: false });
        break;
      }

      case 'end': {
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (room && client.id === room.hostId) {
          removeClientFromRoom(client, { endIfHost: true });
        } else {
          removeClientFromRoom(client, { endIfHost: false });
        }
        break;
      }

      default:
        break;
    }
  });

  ws.on('close', () => {
    removeClientFromRoom(client, { endIfHost: false });
  });

  ws.on('error', () => {
    removeClientFromRoom(client, { endIfHost: false });
  });
});

const heartbeat = setInterval(() => {
  for (const ws of wss.clients) {
    if (ws.readyState !== ws.OPEN) continue;
    ws.ping();
  }
}, HEARTBEAT_INTERVAL_MS);

wss.on('close', () => {
  clearInterval(heartbeat);
});

server.listen(PORT, HOST, () => {
  console.log(`CleanPipe Live Jam server listening on http://${HOST}:${PORT} (WebSocket: /ws)`);
});
