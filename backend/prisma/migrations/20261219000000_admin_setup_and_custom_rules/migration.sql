-- CreateEnum
CREATE TYPE "AuthMode" AS ENUM ('LOCAL_AND_OIDC', 'OIDC_ONLY', 'LOCAL_ONLY');

-- AlterEnum
ALTER TYPE "MetricType" ADD VALUE IF NOT EXISTS 'REPS';
ALTER TYPE "MetricType" ADD VALUE IF NOT EXISTS 'DURATION_SECONDS';
ALTER TYPE "MetricType" ADD VALUE IF NOT EXISTS 'CUSTOM_POINTS';

-- AlterEnum
ALTER TYPE "WinCondition" ADD VALUE IF NOT EXISTS 'DAILY_QUOTA_STREAK';
ALTER TYPE "WinCondition" ADD VALUE IF NOT EXISTS 'LAST_STANDING';
ALTER TYPE "WinCondition" ADD VALUE IF NOT EXISTS 'MULTI_METRIC_POINTS';

-- AlterTable users
ALTER TABLE "users"
  ALTER COLUMN "authentik_sub" DROP NOT NULL,
  ADD COLUMN "is_admin" BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN "password_hash" TEXT;

-- AlterTable competition_templates
ALTER TABLE "competition_templates"
  ADD COLUMN "unit_label" TEXT,
  ADD COLUMN "rules_config" JSONB;

-- AlterTable competitions
ALTER TABLE "competitions"
  ADD COLUMN "unit_label" TEXT,
  ADD COLUMN "rules_config" JSONB;

-- AlterTable competition_participants
ALTER TABLE "competition_participants"
  ADD COLUMN "completed_periods" INTEGER NOT NULL DEFAULT 0,
  ADD COLUMN "missed_periods" INTEGER NOT NULL DEFAULT 0,
  ADD COLUMN "is_eliminated" BOOLEAN NOT NULL DEFAULT false;

-- CreateTable server_settings
CREATE TABLE "server_settings" (
    "id" TEXT NOT NULL DEFAULT 'default',
    "setup_completed" BOOLEAN NOT NULL DEFAULT false,
    "server_name" TEXT NOT NULL DEFAULT 'GuildGain',
    "public_base_url" TEXT,
    "auth_mode" "AuthMode" NOT NULL DEFAULT 'LOCAL_AND_OIDC',
    "oidc_enabled" BOOLEAN NOT NULL DEFAULT false,
    "authentik_issuer_url" TEXT,
    "authentik_jwks_uri" TEXT,
    "authentik_android_client_id" TEXT,
    "authentik_web_client_id" TEXT,
    "authentik_web_client_secret" TEXT,
    "local_jwt_secret" TEXT,
    "apk_download_url" TEXT NOT NULL DEFAULT 'https://github.com/NoahSKipp/GuildGain/releases/latest',
    "updated_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "server_settings_pkey" PRIMARY KEY ("id")
);
