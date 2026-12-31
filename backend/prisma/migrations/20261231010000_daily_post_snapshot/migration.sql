-- Kept on a daily post when its challenge is deleted, so the post can still be shown.
ALTER TABLE "guild_posts" ADD COLUMN "snapshot" JSONB;
