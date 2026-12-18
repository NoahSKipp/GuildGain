#!/bin/sh
set -eu

mkdir -p "${UPLOAD_DIR:-/app/uploads}/avatars"

echo "[entrypoint] Applying Prisma migrations..."
npx prisma migrate deploy

echo "[entrypoint] Seeding sports competition presets..."
node dist/prisma/seed.js

echo "[entrypoint] Starting GuildGain API..."
exec "$@"
