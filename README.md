# GuildGain

**GuildGain** is a self-hosted, gamified social fitness competition platform combining a **built-in Web UI**, a containerized homelab API (Node.js/TypeScript, Fastify, Prisma, PostgreSQL 16, Redis 7, BullMQ), and a companion **Android app** with **Authentik OIDC (PKCE)** authentication and **Google Health Connect** synchronization.

- **Web UI:** Served directly from your self-hosted container at `https://guildgain.yourdomain.com/` (same origin as the API — zero extra containers!)
- **Latest Release (Android APK):** [GitHub Releases](https://github.com/NoahSKipp/GuildGain/releases/latest)
- **Architecture & Formulas:** [`docs/ARCHITECTURE.md`](./docs/ARCHITECTURE.md)
- **OpenAPI 3.1 Specification:** [`docs/openapi.yaml`](./docs/openapi.yaml)

---

## Download Companion Android App (APK)

Download the prebuilt **GuildGain** companion APK directly from GitHub Releases — no Android Studio or recompiling required:

- **Direct Download (`v0.1.0`):** [`GuildGain-v0.1.0.apk`](https://github.com/NoahSKipp/GuildGain/releases/download/v0.1.0/GuildGain-v0.1.0.apk)
- **All Releases:** [https://github.com/NoahSKipp/GuildGain/releases/latest](https://github.com/NoahSKipp/GuildGain/releases/latest)

### Install & Connect to Your Server
1. Download `GuildGain-v0.1.0.apk` on your Android phone (Android 8.0+ / API 26+).
2. Open the APK and allow **Install unknown apps** if prompted.
3. Launch **GuildGain**, enter **only your Server URL** (e.g., `https://guildgain.yourdomain.com`), and tap **Connect**.
4. GuildGain automatically discovers your server's name, Authentik OIDC settings (if enabled), and local sign-in options directly from `GET /api/v1/config` — no Client ID or Issuer URL entry required on mobile.
5. Sign in with **Authentik** or your **local GuildGain account**.

---

## Features

- **Zero-Env Web Admin Setup (`/setup` & `/admin`):** Start the container with just a Postgres password, visit your server URL in a browser to create the first admin account, and optionally configure/test Authentik OIDC discovery right from the Web UI.
- **Single-URL Android Login:** Friends only paste your GuildGain web URL into the Android app — OIDC issuer, Client ID, and auth modes are auto-discovered.
- **Built-in Self-Hosted Web UI (`/`):** Responsive Google Health / Fitbit–inspired React dashboard with dark & light mode, Today vitals & 7-day cadence strip, standing insights, guild leaderboard switcher, complex challenge builder, and quick workout logging.
- **Complex Customizable Competitions:** 12 seeded presets including **365 Progressive Pushups** (Day 1 = 1, +1/day all year = 66,795 total), **Burpee Survival Ladder** (Last Standing elimination + grace days), **Weekday 10K Step Habit** (active days + surplus banking), and **All-Sport Guild Decathlon** (weighted multi-metric scoring + weekend bonus + daily cap).
- **Authentik OIDC + Local Auth (Web & Android):** Dual JWT verification supporting both self-hosted Authentik OIDC PKCE (dynamic JWKS reload with zero restart) and local username/password accounts (`scrypt` + HS256 JWT).
- **Guilds & Social System:** Guild creation with avatar upload, shareable invite codes & web/app deep links (`/join/<code>` and `guildgain://guild/join/<code>`), friend requests, `OWNER` / `ADMIN` / `MEMBER` roles, activity feed, and Redis-cached leaderboards (`All-Time XP`, `Monthly XP`, `Active Streaks`).
- **Anti-Abuse XP Engine:** Deterministic Effort × Logarithmic Duration × Participation Multiplier (capped at `2.5×`) with minimum thresholds, winner-takes-all payouts for **2–3 participants** (`100% / 0%`), top-heavy payouts for **4+ participants** (`75% / 25% / 0%`), fair tie splitting (in daily-quota challenges, players who cleared the same number of days tie, whatever extra they did), and RPG leveling (`100 × level^1.5`).
- **Tiebreakers:** Optional per challenge. When 1st place is tied, the tied players vote on whether to play it off, suggest how, and vote on the suggestions (up to 3 rounds). XP and prizes wait until it is decided; otherwise 1st place is split evenly.
- **Health Connect Sync & Manual Fallback:** Hourly background sync via `WorkManager`, pull-to-refresh sync, backend deduplication by `(user_id, external_record_id)`, plus quick-log sheets for strength volume, reps, duration, and general metrics.

---

## 1. Self-Hosted Homelab Deployment (Copy-Paste Docker Compose)

Create an empty directory on your server (e.g. `mkdir guildgain && cd guildgain`), save both files below, set `POSTGRES_PASSWORD` in `.env`, and run `docker compose up -d`. Then open `https://guildgain.yourdomain.com/` to complete the one-time Web Admin setup (`/setup`).

### `docker-compose.yml`

```yaml
services:
  db:
    image: postgres:16-alpine
    restart: unless-stopped
    environment:
      POSTGRES_USER: ${POSTGRES_USER:-guildgain}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?POSTGRES_PASSWORD must be set}
      POSTGRES_DB: ${POSTGRES_DB:-guildgain}
      TZ: ${TZ:-Europe/Berlin}
    volumes:
      - postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${POSTGRES_USER:-guildgain} -d ${POSTGRES_DB:-guildgain}"]
      interval: 10s
      timeout: 5s
      retries: 5
      start_period: 10s
    networks:
      - guildgain_internal

  redis:
    image: redis:7-alpine
    restart: unless-stopped
    command: ["redis-server", "--appendonly", "yes"]
    environment:
      TZ: ${TZ:-Europe/Berlin}
    volumes:
      - redis_data:/data
    healthcheck:
      test: ["CMD", "redis-cli", "ping"]
      interval: 10s
      timeout: 5s
      retries: 5
      start_period: 5s
    networks:
      - guildgain_internal

  api:
    image: ghcr.io/noahskipp/guildgain-api:latest
    restart: unless-stopped
    ports:
      - "127.0.0.1:${API_PORT:-8080}:8080"
    environment:
      NODE_ENV: ${NODE_ENV:-production}
      PORT: "8080"
      HOST: "0.0.0.0"
      APP_URL: ${APP_URL:-http://127.0.0.1:8080}
      PUBLIC_BASE_URL: ${PUBLIC_BASE_URL:-http://127.0.0.1:8080}
      DATABASE_URL: ${DATABASE_URL:-postgresql://${POSTGRES_USER:-guildgain}:${POSTGRES_PASSWORD}@db:5432/${POSTGRES_DB:-guildgain}?schema=public}
      REDIS_URL: ${REDIS_URL:-redis://redis:6379}
      JWT_SECRET: ${JWT_SECRET:-}
      # Optional: configure Authentik in Web UI (/setup or /admin) or pre-seed here
      AUTHENTIK_ISSUER_URL: ${AUTHENTIK_ISSUER_URL:-}
      AUTHENTIK_JWKS_URI: ${AUTHENTIK_JWKS_URI:-}
      AUTHENTIK_CLIENT_ID: ${AUTHENTIK_CLIENT_ID:-}
      AUTHENTIK_AUDIENCE: ${AUTHENTIK_AUDIENCE:-}
      AUTHENTIK_WEB_CLIENT_ID: ${AUTHENTIK_WEB_CLIENT_ID:-}
      AUTHENTIK_WEB_CLIENT_SECRET: ${AUTHENTIK_WEB_CLIENT_SECRET:-}
      UPLOAD_DIR: ${UPLOAD_DIR:-/app/uploads}
      UPLOAD_MAX_SIZE_MB: ${UPLOAD_MAX_SIZE_MB:-5}
      CORS_ORIGINS: ${CORS_ORIGINS:-*}
      LOG_LEVEL: ${LOG_LEVEL:-info}
      TZ: ${TZ:-Europe/Berlin}
    volumes:
      - uploads_data:/app/uploads
    depends_on:
      db:
        condition: service_healthy
      redis:
        condition: service_healthy
    healthcheck:
      test: ["CMD-SHELL", "wget -qO- http://127.0.0.1:8080/health || exit 1"]
      interval: 15s
      timeout: 5s
      retries: 5
      start_period: 25s
    networks:
      - guildgain_internal

volumes:
  postgres_data:
  redis_data:
  uploads_data:

networks:
  guildgain_internal:
    driver: bridge
```

### `.env`

```dotenv
NODE_ENV=production
API_PORT=8080
APP_URL=https://guildgain.yourdomain.com
PUBLIC_BASE_URL=https://guildgain.yourdomain.com
CORS_ORIGINS=*
LOG_LEVEL=info
TZ=Europe/Berlin

POSTGRES_USER=guildgain
POSTGRES_PASSWORD=change_me_strong_password
POSTGRES_DB=guildgain

REDIS_URL=redis://redis:6379

# Optional: leave blank to configure Authentik OIDC via the Web UI (/setup or /admin)
# AUTHENTIK_ISSUER_URL=https://auth.yourdomain.com/application/o/guildgain/
# AUTHENTIK_JWKS_URI=https://auth.yourdomain.com/application/o/guildgain/jwks/
# AUTHENTIK_CLIENT_ID=guildgain-android
# AUTHENTIK_AUDIENCE=guildgain-android
# AUTHENTIK_WEB_CLIENT_ID=guildgain-web
# AUTHENTIK_WEB_CLIENT_SECRET=

UPLOAD_DIR=/app/uploads
UPLOAD_MAX_SIZE_MB=5
BACKUP_RETENTION_DAYS=14
```

### Start & Verify

```bash
docker compose up -d
docker compose ps
curl -s http://127.0.0.1:8080/health
curl -sI http://127.0.0.1:8080/ | head -n 5
```

Expected health response:

```json
{"status":"ok","db":"ok","redis":"ok","timestamp":"..."}
```

The Compose stack runs three isolated services on `guildgain_internal`:
- `db` — PostgreSQL 16 Alpine (`postgres_data` volume, `pg_isready` healthcheck, no exposed host port)
- `redis` — Redis 7 Alpine with AOF persistence (`redis_data` volume, `redis-cli ping` healthcheck)
- `api` — Fastify TypeScript API + bundled React Web UI (non-root UID `1001`, auto-runs `prisma migrate deploy` and idempotent seeding of all 12 sports & custom-rule presets on startup, mounts `uploads_data:/app/uploads`, bound only to `127.0.0.1:8080`)

Open `https://guildgain.yourdomain.com/` for the **Web UI**, or `/docs` for interactive OpenAPI documentation. If you prefer building locally from source inside a clone of this repo, use the root [`docker-compose.yml`](./docker-compose.yml) with `docker compose up -d --build`.

---

## 2. Reverse Proxy Integration

### Cloudflare Tunnel (`cloudflared`)
Add an ingress rule pointing your public hostname to the localhost-bound API port (or run `cloudflared` on `guildgain_internal` targeting `http://api:8080`):

```yaml
ingress:
  - hostname: guildgain.yourdomain.com
    service: http://127.0.0.1:8080
  - service: http_status:404
```

### Traefik (Docker Labels)
Join `api` to your external Traefik proxy network (e.g., `proxy`) and add:

```yaml
labels:
  - "traefik.enable=true"
  - "traefik.http.routers.guildgain.rule=Host(`guildgain.yourdomain.com`)"
  - "traefik.http.routers.guildgain.entrypoints=websecure"
  - "traefik.http.routers.guildgain.tls.certresolver=letsencrypt"
  - "traefik.http.services.guildgain.loadbalancer.server.port=8080"
```

### Nginx

```nginx
server {
    listen 443 ssl http2;
    server_name guildgain.yourdomain.com;

    client_max_body_size 10M;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

---

## 3. Authentik OAuth2 / OpenID Provider Setup

1. In Authentik Admin (`Applications -> Providers -> Create -> OAuth2/OpenID Provider`):
   - **Name:** `GuildGain`
   - **Authorization flow:** `default-provider-authorization-explicit-consent` (or implicit)
   - **Client type:** `Public` (works for both Android Authorization Code + PKCE and the Web UI PKCE flow without a secret)
   - **Client ID:** `guildgain-android`
   - **Redirect URIs / Origins (Strict):**
     - `https://guildgain.yourdomain.com/auth/callback` (Web UI)
     - `com.guildgain.auth://callback` (Android companion app)
     - `com.guildgain.auth://logout` (optional Android post-logout redirect)
   - **Signing Key:** Select your RSA RS256 signing certificate (e.g., `authentik Self-signed Certificate`)
   - **Scopes:** `openid`, `profile`, `email` (plus `offline_access` for refresh tokens)
   - **Subject mode:** `Based on the User's hashed ID` (default, immutable `sub` claim)
   - **Include claims in id_token:** Enabled
2. Create an Application (`Applications -> Applications -> Create`) with slug `guildgain`, bound to the `GuildGain` provider.
3. Copy the discovered values into `.env` (and into the Android app's **Edit Server** screen or `android/local.properties`):
   - `AUTHENTIK_ISSUER_URL`: `https://auth.yourdomain.com/application/o/guildgain/` (keep trailing slash matching Authentik's `issuer` claim!)
   - `AUTHENTIK_JWKS_URI`: `https://auth.yourdomain.com/application/o/guildgain/jwks/`
   - `AUTHENTIK_CLIENT_ID`: `guildgain-android`
   - `AUTHENTIK_AUDIENCE`: `guildgain-android`

---

## 4. Building the Android App from Source (Optional)

If you want to build your own APK instead of downloading from [Releases](https://github.com/NoahSKipp/GuildGain/releases/latest), copy `android/local.properties.example` to `android/local.properties`:

```properties
sdk.dir=/path/to/Android/Sdk
API_BASE_URL=https://guildgain.yourdomain.com/
AUTHENTIK_ISSUER_URL=https://auth.yourdomain.com/application/o/guildgain/
AUTHENTIK_CLIENT_ID=guildgain-android
AUTHENTIK_REDIRECT_URI=com.guildgain.auth://callback
DEEP_LINK_HOST=guildgain.yourdomain.com
```

Build the APK and run unit tests:

```bash
cd android
./gradlew assembleDebug testDebugUnitTest
```

The APK is generated at `android/app/build/outputs/apk/debug/app-debug.apk`.

---

## 5. PostgreSQL Backup & Restore

Run the included backup script (reads credentials from `.env`, dumps with `--no-owner --no-acl`, compresses with `gzip -9`, verifies archive integrity, and prunes files older than `BACKUP_RETENTION_DAYS`):

```bash
./scripts/backup.sh
```

Schedule nightly backups via cron (`crontab -e`):

```cron
0 3 * * * cd /srv/guildgain && ./scripts/backup.sh >> /var/log/guildgain-backup.log 2>&1
```

Restore from a backup archive:

```bash
gunzip -c backups/guildgain_YYYYMMDD_HHMMSS.sql.gz \
  | docker compose exec -T db psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"
```

---

## 6. Local Development & Tests

### Web UI
```bash
cd web
npm install
npm run typecheck
npm run build
npm run dev   # proxies /api, /uploads, /health -> http://127.0.0.1:8080
```

### Backend
```bash
cd backend
npm install
npx prisma generate
npm run typecheck
npm run build
npx vitest run tests/xp-engine.test.ts
```

For full end-to-end tests (`tests/e2e.test.ts`), ensure PostgreSQL 16 and Redis 7 are reachable and run:

```bash
DATABASE_URL=postgresql://guildgain:guildgain@127.0.0.1:5432/guildgain_test \
REDIS_URL=redis://127.0.0.1:6379 \
npx vitest run tests/e2e.test.ts
```
