# GuildGain System Architecture

**GuildGain** is a self-hosted, gamified social fitness competition platform built as an Android Jetpack Compose client backed by a containerized Node.js (TypeScript + Fastify + Prisma) homelab API, PostgreSQL 16, and Redis 7.

## 1. Repository Layout

```text
GuildGain/
├── .env.example                 # Environment template for homelab deployment
├── .gitignore
├── docker-compose.yml           # Isolated Compose stack (db, redis, api)
├── README.md                    # Setup, Authentik OIDC, proxy & backup guide
├── scripts/
│   └── backup.sh                # Safe pg_dump | gzip backup + retention pruning
├── docs/
│   ├── ARCHITECTURE.md          # This document
│   └── openapi.yaml             # OpenAPI 3.1.0 contract
├── backend/
│   ├── Dockerfile               # Multi-stage non-root Alpine container
│   ├── docker-entrypoint.sh     # Auto-migrate + idempotent seed + start server
│   ├── package.json
│   ├── tsconfig.json
│   ├── prisma/
│   │   ├── schema.prisma        # PostgreSQL 16 data model
│   │   ├── migrations/          # Generated SQL migrations
│   │   └── seed.ts              # 8 seeded sports-centered competition presets
│   ├── src/
│   │   ├── app.ts               # Fastify factory (testable via app.inject)
│   │   ├── server.ts            # Production entrypoint & graceful shutdown
│   │   ├── config/env.ts        # Zod-validated configuration
│   │   ├── lib/                 # Prisma & Redis singletons
│   │   ├── plugins/auth.ts      # Authentik JWKS JWT verifier & user sync
│   │   ├── services/            # XP engine, competitions, badges, uploads
│   │   ├── jobs/                # BullMQ competition lifecycle scheduler
│   │   └── routes/              # REST API modules (/health, /api/v1/*)
│   └── tests/
│       ├── xp-engine.test.ts    # Pure unit tests for XP & level formulas
│       └── e2e.test.ts          # Full Postgres + Redis + JWKS integration suite
└── android/
    ├── build.gradle.kts
    ├── settings.gradle.kts
    ├── gradle.properties
    ├── local.properties.example
    ├── gradle/libs.versions.toml
    └── app/
        ├── build.gradle.kts
        └── src/
            ├── main/
            │   ├── AndroidManifest.xml
            │   └── java/com/guildgain/app/
            │       ├── GuildGainApp.kt
            │       ├── MainActivity.kt
            │       ├── core/    # auth, database (Room), health, network, theme
            │       ├── data/    # Offline-first repository
            │       └── ui/      # Compose screens, ViewModels, nav, components
            └── test/            # Pure JVM unit tests (Health Connect mapper, volume calc)
```

## 2. Database Entity-Relationship Diagram

```mermaid
erDiagram
    users ||--o{ guilds : "owns"
    users ||--o{ guild_members : "joins"
    guilds ||--o{ guild_members : "has"
    users ||--o{ friendships : "requests"
    users ||--o{ friendships : "receives"
    users ||--o{ competition_templates : "creates"
    guilds ||--o{ competition_templates : "scopes"
    competition_templates ||--o{ competitions : "instantiates"
    guilds ||--o{ competitions : "hosts"
    users ||--o{ competitions : "creates"
    competitions ||--o{ competition_participants : "enrolls"
    users ||--o{ competition_participants : "competes"
    users ||--o{ activity_logs : "records"
    competitions ||--o{ activity_logs : "tracks"
    users ||--o{ xp_ledger : "earns"
    competitions ||--o{ xp_ledger : "awards"
    guilds ||--o{ guild_events : "publishes"

    users {
        uuid id PK
        string authentik_sub UK
        string username UK
        string display_name
        string email
        string avatar_url
        int total_xp
        int level
        int current_streak
        int longest_streak
        datetime last_activity_date
        datetime created_at
    }
    guilds {
        uuid id PK
        string name
        string description
        string avatar_url
        string invite_code UK
        uuid owner_id FK
        datetime created_at
    }
    guild_members {
        uuid guild_id PK,FK
        uuid user_id PK,FK
        enum role
        datetime joined_at
    }
    friendships {
        uuid requester_id PK,FK
        uuid addressee_id PK,FK
        enum status
        datetime created_at
    }
    competition_templates {
        uuid id PK
        uuid creator_id FK
        uuid guild_id FK
        bool is_system_preset
        string name
        enum sport_category
        enum metric_type
        enum win_condition
        float default_target_value
        int default_duration_hours
    }
    competitions {
        uuid id PK
        uuid template_id FK
        uuid guild_id FK
        uuid creator_id FK
        string name
        enum sport_category
        enum metric_type
        enum win_condition
        float target_value
        datetime start_time
        datetime end_time
        enum status
        int calculated_xp_pool
        uuid winner_user_id FK
        datetime settled_at
    }
    competition_participants {
        uuid competition_id PK,FK
        uuid user_id PK,FK
        float current_value
        int final_rank
        int xp_awarded
        datetime goal_completed_at
        datetime joined_at
    }
    activity_logs {
        uuid id PK
        uuid user_id FK
        uuid competition_id FK
        enum source
        string external_record_id
        enum metric_type
        float value
        json metadata
        datetime recorded_at
    }
    xp_ledger {
        uuid id PK
        uuid user_id FK
        uuid competition_id FK
        int amount
        string reason
        datetime created_at
    }
    guild_events {
        uuid id PK
        uuid guild_id FK
        uuid actor_user_id FK
        string event_type
        string summary
        json metadata
        datetime created_at
    }
```

Key integrity constraints:
- `activity_logs` enforces `UNIQUE (user_id, external_record_id)` so repeated Health Connect syncs are completely idempotent and never double-count progress.
- `competitions` is indexed on `(status, end_time)`, `(status, start_time)`, and `(guild_id, status)` for fast scheduler sweeps and tab queries.

## 3. Authentication Flow (Authentik OIDC PKCE + JWKS)

```mermaid
sequenceDiagram
    participant App as Android App (AppAuth)
    participant IdP as Authentik OIDC Provider
    participant API as GuildGain API (Fastify)
    participant DB as PostgreSQL 16

    App->>IdP: Discovery (/.well-known/openid-configuration)
    App->>IdP: Authorization Request (PKCE S256, public client)
    IdP-->>App: Redirect com.guildgain.auth://callback?code=...
    App->>IdP: Token Exchange (code + code_verifier)
    IdP-->>App: Access JWT + ID Token + Refresh Token
    Note over App: Stored in EncryptedSharedPreferences (Android Keystore)
    App->>API: GET /api/v1/me (Authorization: Bearer <JWT>)
    API->>IdP: Fetch/cache JWKS (jose createRemoteJWKSet)
    API->>API: Verify RS256 signature, issuer, audience, expiry
    API->>DB: Upsert user by authentik_sub (preserve uploaded avatar)
    DB-->>API: User record
    API-->>App: 200 OK { user, levelProgress, badges }
```

## 4. Algorithmic XP Engine Specification

Implemented purely in `backend/src/services/xp-engine.ts`:

- **Constants:** `BASE_XP = 100`, `MAX_POOL_XP = 10000`, `MIN_DURATION_HOURS = 1`, `MIN_ACTIVE_PARTICIPANTS = 2`.
- **Reference units & minimum anti-farming thresholds:**
  - `DISTANCE_KM`: ref `5`, min `1`
  - `STEPS`: ref `10000`, min `1000`
  - `VOLUME_KG`: ref `10000`, min `500`
  - `ACTIVE_MINUTES`: ref `60`, min `15`
  - `CALORIES_KCAL`: ref `500`, min `100`
  - `WORKOUT_COUNT`: ref `3`, min `1`
- **Sport intensity multipliers:**
  - `RUNNING`: `1.25`, `STRENGTH`: `1.20`, `SWIMMING`: `1.25`, `CYCLING`: `1.15`, `GENERAL_FITNESS`: `1.05`, `WALKING`: `1.00`.
- **Formulas:**
  - `effortScore = clamp((effectiveValue / refUnit) ^ 0.75 * sportMultiplier, 0.25, 10.0)`
  - `durationFactor = 1 + 0.35 * ln(durationHours / 24 + 1)`
  - `participationMultiplier = min(2.5, 1 + 0.15 * (activeParticipants - 1))`
  - `TotalPoolXP = min(10000, round(100 * effortScore * durationFactor * participationMultiplier))`
- **Payout Distribution:**
  - `< 2` active participants (below min threshold): `0 XP` awarded (anti-farming).
  - **2–3 active participants:** Winner-takes-all (`100%` to 1st, `0%` to 2nd and 3rd).
  - **4+ active participants:** Top-heavy split (`75%` to 1st, `25%` to 2nd, `0%` to 3rd+).
  - **Ties:** Standard competition ranking; tied players evenly split the combined payout weights of the occupied slots (`floor(poolXp * sumWeights / tieCount)`).
- **RPG Progression Curve:**
  - `XP_for_next_level = round(100 * (level ^ 1.5))`

## 5. Competition Lifecycle

```mermaid
stateDiagram-v2
    [*] --> UPCOMING : Created with future start_time
    [*] --> ACTIVE : Created with start_time <= now
    UPCOMING --> ACTIVE : BullMQ activate job / 60s sweep
    ACTIVE --> COMPLETED : end_time reached OR FIRST_TO_GOAL clinched
    UPCOMING --> CANCELLED : Creator / Guild Admin cancels
    ACTIVE --> CANCELLED : Creator / Guild Admin cancels
    COMPLETED --> [*]
    CANCELLED --> [*]
```

Settlement runs inside a Prisma `$transaction` guarded by an atomic `updateMany({ where: { id, status: 'ACTIVE' }, data: { status: 'COMPLETED' } })`, preventing duplicate XP awards even under concurrent early-finish and cron-sweep execution.

## 6. Health Connect Sync & Strength Fallback

- Android reads `StepsRecord`, `DistanceRecord`, `ExerciseSessionRecord`, `ActiveCaloriesBurnedRecord`, and `TotalCaloriesBurnedRecord` via `HealthConnectClient`.
- Every record is mapped to a deterministic `external_record_id` (`hc:<metadata.id>`, and `hc:<metadata.id>:workout` for workout counts alongside session duration).
- Strength / gym volume (`VOLUME_KG`) supports both Health Connect exercise sessions and a clean manual quick-log bottom sheet (`sets * reps * weightKg`), submitted to `POST /api/v1/activities/manual`.
- Periodic background synchronization runs every 1 hour via Android `WorkManager` (`HiltWorkerFactory`), supplemented by pull-to-refresh on the Home screen.

## 7. REST API Summary

Full JSON schemas live in [`docs/openapi.yaml`](./openapi.yaml).

| Group | Method & Path | Purpose |
| --- | --- | --- |
| Health | `GET /health` | Readiness probe (DB + Redis) |
| Users | `GET /api/v1/me` | Current profile, level progress, badges |
| Users | `PATCH /api/v1/me` | Update display name / username |
| Users | `POST /api/v1/me/avatar` | Upload user avatar (`multipart/form-data`) |
| Users | `GET /api/v1/me/xp-history` | Paginated XP ledger |
| Users | `GET /api/v1/users/search` | Search users by username/display name |
| Friends | `GET /api/v1/friends` | Accepted friends + incoming/outgoing requests |
| Friends | `POST /api/v1/friends/request` | Send friend request |
| Friends | `POST /api/v1/friends/:requesterId/accept` | Accept request |
| Friends | `POST /api/v1/friends/:requesterId/decline` | Decline request |
| Friends | `DELETE /api/v1/friends/:friendId` | Remove friend |
| Guilds | `GET /api/v1/guilds` | List user's guilds |
| Guilds | `POST /api/v1/guilds` | Create guild (creator becomes `OWNER`) |
| Guilds | `GET /api/v1/guilds/:guildId` | Guild details & members |
| Guilds | `PATCH /api/v1/guilds/:guildId` | Update guild info (`OWNER`/`ADMIN`) |
| Guilds | `POST /api/v1/guilds/:guildId/avatar` | Upload guild avatar (`OWNER`/`ADMIN`) |
| Guilds | `POST /api/v1/guilds/join` | Join guild by `inviteCode` |
| Guilds | `POST /api/v1/guilds/:guildId/invite-code/rotate` | Rotate invite code (`OWNER`/`ADMIN`) |
| Guilds | `PATCH /api/v1/guilds/:guildId/members/:userId` | Change member role (`OWNER`) |
| Guilds | `DELETE /api/v1/guilds/:guildId/members/:userId` | Remove member or leave |
| Guilds | `GET /api/v1/guilds/:guildId/leaderboard` | `all_time`, `monthly`, or `streaks` (Redis cached) |
| Guilds | `GET /api/v1/guilds/:guildId/feed` | Guild activity & competition events |
| Templates | `GET /api/v1/templates` | System presets + user/guild templates |
| Templates | `POST /api/v1/templates` | Create custom template |
| Templates | `DELETE /api/v1/templates/:templateId` | Delete custom template |
| Competitions | `GET /api/v1/competitions` | List (`ACTIVE`/`UPCOMING`/`COMPLETED`) |
| Competitions | `POST /api/v1/competitions` | Create competition (+ optional `saveAsTemplate`) |
| Competitions | `POST /api/v1/competitions/preview-xp` | Live XP pool preview for builder UI |
| Competitions | `GET /api/v1/competitions/:competitionId` | Full details & ranked leaderboard |
| Competitions | `POST /api/v1/competitions/:competitionId/join` | Join competition |
| Competitions | `POST /api/v1/competitions/:competitionId/leave` | Leave competition |
| Competitions | `POST /api/v1/competitions/:competitionId/cancel` | Cancel competition |
| Activities | `POST /api/v1/activities/sync` | Batch Health Connect sync (deduplicated) |
| Activities | `POST /api/v1/activities/manual` | Manual activity or strength volume log |
| Activities | `GET /api/v1/activities/me` | Recent user activity logs |
