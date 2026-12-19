-- CreateTable guild_role_tiers
CREATE TABLE "guild_role_tiers" (
    "id" UUID NOT NULL,
    "guild_id" UUID NOT NULL,
    "name" TEXT NOT NULL,
    "description" TEXT,
    "color" TEXT,
    "position" INTEGER NOT NULL DEFAULT 0,
    "is_default" BOOLEAN NOT NULL DEFAULT false,
    "permissions" TEXT[] DEFAULT ARRAY[]::TEXT[],
    "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "guild_role_tiers_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE UNIQUE INDEX "guild_role_tiers_guild_id_name_key" ON "guild_role_tiers"("guild_id", "name");

-- CreateIndex
CREATE INDEX "guild_role_tiers_guild_id_position_idx" ON "guild_role_tiers"("guild_id", "position");

-- AddForeignKey
ALTER TABLE "guild_role_tiers" ADD CONSTRAINT "guild_role_tiers_guild_id_fkey" FOREIGN KEY ("guild_id") REFERENCES "guilds"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AlterTable guild_members
ALTER TABLE "guild_members"
  ADD COLUMN "tier_id" UUID;

-- CreateIndex
CREATE INDEX "guild_members_tier_id_idx" ON "guild_members"("tier_id");

-- AddForeignKey
ALTER TABLE "guild_members" ADD CONSTRAINT "guild_members_tier_id_fkey" FOREIGN KEY ("tier_id") REFERENCES "guild_role_tiers"("id") ON DELETE SET NULL ON UPDATE CASCADE;
