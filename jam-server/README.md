# CleanPipe Live Jam Server

Lightweight, zero-database WebSocket sync server for **CleanPipe Play Mode Live Jam**.

## Features
- Authoritative room state (queue, active track, play/pause, speed, queue provenance, and server-timestamped position)
- Built-in clock offset sync (`ping`/`pong`) and protocol version handshake (`v2`)
- Live participant presence, host kick/reorder controls, and optional room passwords ("friends only")
- Shareable Open Graph invite pages (`/join/<CODE>`) with deep-link button (`cleanpipe://jam`) and app download fallback
- Per-IP room-creation rate limiting, per-room capacity limits, structured JSON logs, `/healthz`, `/stats`, and graceful `SIGTERM` restarts
- Optional `PUBLIC_PATH` reverse-proxy mounting (e.g. `PUBLIC_PATH=/jam`) and `PUBLIC_URL` canonical invite links

## One-Command Self-Hosting

### Docker Compose
```bash
cd jam-server
docker compose up -d
```

### Fly.io
```bash
cd jam-server
fly launch --copy-config
```

### Render
Connect this repository in Render and point Blueprints to `jam-server/render.yaml`.

### Local Node.js
```bash
cd jam-server
npm install
npm start
```
The server listens on `http://0.0.0.0:8787` (WebSocket at `/ws`, health check at `/healthz`, stats at `/stats`).

> **Note about quick tunnels (e.g. `trycloudflare.com`):** Quick tunnels are **ephemeral**—their hostname changes every time the tunnel restarts, and long random hostnames are easy to mistype. Use quick tunnels only for short local tests, and deploy to Render, Fly.io, or Docker with a stable HTTPS domain for everyday listening. In **debug** Android builds, you can also test directly against `http://192.168.x.x:8787` on your local Wi-Fi without any tunnel.

## Connecting from CleanPipe
1. Paste your server URL (for example `https://jam.yourdomain.com`) into Play Mode → **•••** → **Live Jam** and tap **Test**, **or**
2. Bake a default server URL into your Android build via `local.properties` or the `JAM_SERVER_URL` CI environment variable:
   ```properties
   jam.server.url=https://jam.yourdomain.com
   ```
