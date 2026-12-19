-- Add nullable JSONB column for per-user preferences (safe for existing homelab DBs)
ALTER TABLE "users" ADD COLUMN IF NOT EXISTS "preferences" JSONB;
