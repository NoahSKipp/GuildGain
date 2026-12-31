-- One line a guild member wrote about another who missed a day.
-- CreateTable
CREATE TABLE "guild_roasts" (
    "id" UUID NOT NULL,
    "guild_id" UUID NOT NULL,
    "local_date" TEXT NOT NULL,
    "author_id" UUID NOT NULL,
    "target_id" UUID NOT NULL,
    "text" TEXT NOT NULL,
    "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "guild_roasts_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE UNIQUE INDEX "guild_roasts_guild_id_local_date_author_id_target_id_key" ON "guild_roasts"("guild_id", "local_date", "author_id", "target_id");

-- AddForeignKey
ALTER TABLE "guild_roasts" ADD CONSTRAINT "guild_roasts_guild_id_fkey" FOREIGN KEY ("guild_id") REFERENCES "guilds"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "guild_roasts" ADD CONSTRAINT "guild_roasts_author_id_fkey" FOREIGN KEY ("author_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "guild_roasts" ADD CONSTRAINT "guild_roasts_target_id_fkey" FOREIGN KEY ("target_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;
