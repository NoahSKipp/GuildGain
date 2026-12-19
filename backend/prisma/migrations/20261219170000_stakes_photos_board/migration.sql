CREATE TYPE "ProgressPhotoPolicy" AS ENUM ('NONE', 'EVERY_LOG', 'WEEKLY', 'MONTHLY');
CREATE TYPE "StakeType" AS ENUM ('XP_ONLY', 'CUSTOM', 'MONEY');
CREATE TYPE "SuggestionKind" AS ENUM ('PENALTY', 'PRIZE');
CREATE TYPE "SuggestionStatus" AS ENUM ('PENDING', 'ACCEPTED', 'DECLINED');

ALTER TABLE "competitions"
  ADD COLUMN "photo_policy" "ProgressPhotoPolicy" NOT NULL DEFAULT 'NONE',
  ADD COLUMN "stake_type" "StakeType" NOT NULL DEFAULT 'XP_ONLY',
  ADD COLUMN "prize_text" TEXT,
  ADD COLUMN "penalty_text" TEXT,
  ADD COLUMN "stake_amount" DOUBLE PRECISION,
  ADD COLUMN "stake_currency" TEXT;

ALTER TABLE "competition_participants" ADD COLUMN "stake_accepted_at" TIMESTAMP(3);

CREATE TABLE "progress_photos" (
  "id" UUID NOT NULL,
  "user_id" UUID NOT NULL,
  "competition_id" UUID NOT NULL,
  "image_url" TEXT NOT NULL,
  "caption" TEXT,
  "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "progress_photos_pkey" PRIMARY KEY ("id")
);
CREATE INDEX "progress_photos_competition_id_created_at_idx" ON "progress_photos"("competition_id", "created_at");
CREATE INDEX "progress_photos_user_id_competition_id_created_at_idx" ON "progress_photos"("user_id", "competition_id", "created_at");
ALTER TABLE "progress_photos" ADD CONSTRAINT "progress_photos_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "progress_photos" ADD CONSTRAINT "progress_photos_competition_id_fkey" FOREIGN KEY ("competition_id") REFERENCES "competitions"("id") ON DELETE CASCADE ON UPDATE CASCADE;

CREATE TABLE "guild_posts" (
  "id" UUID NOT NULL,
  "guild_id" UUID NOT NULL,
  "author_id" UUID NOT NULL,
  "text" TEXT,
  "image_url" TEXT,
  "competition_id" UUID,
  "progress_photo_id" UUID,
  "is_visible" BOOLEAN NOT NULL DEFAULT true,
  "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "guild_posts_pkey" PRIMARY KEY ("id")
);
CREATE INDEX "guild_posts_guild_id_created_at_idx" ON "guild_posts"("guild_id", "created_at");
CREATE INDEX "guild_posts_author_id_idx" ON "guild_posts"("author_id");
ALTER TABLE "guild_posts" ADD CONSTRAINT "guild_posts_guild_id_fkey" FOREIGN KEY ("guild_id") REFERENCES "guilds"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "guild_posts" ADD CONSTRAINT "guild_posts_author_id_fkey" FOREIGN KEY ("author_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "guild_posts" ADD CONSTRAINT "guild_posts_progress_photo_id_fkey" FOREIGN KEY ("progress_photo_id") REFERENCES "progress_photos"("id") ON DELETE SET NULL ON UPDATE CASCADE;

CREATE TABLE "stake_suggestions" (
  "id" UUID NOT NULL,
  "competition_id" UUID NOT NULL,
  "user_id" UUID NOT NULL,
  "kind" "SuggestionKind" NOT NULL,
  "text" TEXT NOT NULL,
  "status" "SuggestionStatus" NOT NULL DEFAULT 'PENDING',
  "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "resolved_at" TIMESTAMP(3),
  CONSTRAINT "stake_suggestions_pkey" PRIMARY KEY ("id")
);
CREATE INDEX "stake_suggestions_competition_id_status_idx" ON "stake_suggestions"("competition_id", "status");
ALTER TABLE "stake_suggestions" ADD CONSTRAINT "stake_suggestions_competition_id_fkey" FOREIGN KEY ("competition_id") REFERENCES "competitions"("id") ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE "stake_suggestions" ADD CONSTRAINT "stake_suggestions_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

CREATE TABLE "notifications" (
  "id" UUID NOT NULL,
  "user_id" UUID NOT NULL,
  "type" TEXT NOT NULL,
  "title" TEXT NOT NULL,
  "body" TEXT NOT NULL,
  "data" JSONB,
  "read_at" TIMESTAMP(3),
  "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "notifications_pkey" PRIMARY KEY ("id")
);
CREATE INDEX "notifications_user_id_read_at_created_at_idx" ON "notifications"("user_id", "read_at", "created_at");
ALTER TABLE "notifications" ADD CONSTRAINT "notifications_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;
