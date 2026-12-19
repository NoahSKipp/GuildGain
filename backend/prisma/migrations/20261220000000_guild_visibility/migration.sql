-- Guilds are open (public) by default; owners can make them invite-only.
ALTER TABLE "guilds" ADD COLUMN "is_public" BOOLEAN NOT NULL DEFAULT true;
