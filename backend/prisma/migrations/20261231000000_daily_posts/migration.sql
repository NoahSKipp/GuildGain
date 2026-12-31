-- A daily challenge post is a guild post that remembers which local day it covers.
-- Ordinary board posts leave these columns NULL, so the unique index ignores them.
ALTER TABLE "guild_posts"
  ADD COLUMN "local_date" TEXT,
  ADD COLUMN "day_start" TIMESTAMP(3),
  ADD COLUMN "day_end" TIMESTAMP(3);

CREATE UNIQUE INDEX "guild_posts_author_id_competition_id_local_date_key"
  ON "guild_posts"("author_id", "competition_id", "local_date");
