# CleanPipe Live Jam Server

Lightweight, zero-database WebSocket sync server for **CleanPipe Play Mode Live Jam**.

## Features
- Authoritative room state (queue, active track, play/pause, speed, and server-timestamped position)
- Built-in clock offset sync (`ping`/`pong`) for tight multi-device playback alignment
- Live participant presence & host controls ("Let guests control playback & queue")
- Shareable web invite links (`/join/<CODE>`) that open directly in CleanPipe via `cleanpipe://jam`
- Strict input validation, host token verification, payload caps, and per-socket rate limiting

## Quick Start (Local)
```bash
cd jam-server
npm install
npm start
```
The server runs on `http://0.0.0.0:8787` (WebSocket at `/ws`, health check at `/healthz`).

## Deploy (HTTPS / WSS)
Deploy this `jam-server/` folder to **Render**, **Fly.io**, **Railway**, **Google Cloud Run**, or any Docker host using the included `Dockerfile`.

Then either:
1. Paste your server URL (for example `https://jam.yourdomain.com`) into Play Mode → **•••** → **Live Jam**, **or**
2. Bake a default server URL into your Android build via `local.properties`:
   ```properties
   jam.server.url=https://jam.yourdomain.com
   ```
