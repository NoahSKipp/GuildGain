-- CreateEnum
CREATE TYPE "TiebreakerPhase" AS ENUM ('CONSENT', 'SUGGEST', 'VOTE', 'PLAY', 'JUDGE', 'DONE');

-- AlterTable
ALTER TABLE "competitions" ADD COLUMN     "tiebreaker_enabled" BOOLEAN NOT NULL DEFAULT false;

-- CreateTable
CREATE TABLE "tiebreakers" (
    "id" UUID NOT NULL,
    "competition_id" UUID NOT NULL,
    "phase" "TiebreakerPhase" NOT NULL DEFAULT 'CONSENT',
    "player_ids" UUID[],
    "round" INTEGER NOT NULL DEFAULT 1,
    "deadline" TIMESTAMP(3) NOT NULL,
    "play_start" TIMESTAMP(3),
    "rule" JSONB,
    "target_value" DOUBLE PRECISION,
    "outcome" TEXT,
    "winner_ids" UUID[] DEFAULT ARRAY[]::UUID[],
    "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "tiebreakers_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "tiebreaker_options" (
    "id" UUID NOT NULL,
    "tiebreaker_id" UUID NOT NULL,
    "user_id" UUID,
    "rule" JSONB NOT NULL,
    "active" BOOLEAN NOT NULL DEFAULT true,
    "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "tiebreaker_options_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "tiebreaker_votes" (
    "tiebreaker_id" UUID NOT NULL,
    "phase" "TiebreakerPhase" NOT NULL,
    "round" INTEGER NOT NULL,
    "user_id" UUID NOT NULL,
    "choices" TEXT[],

    CONSTRAINT "tiebreaker_votes_pkey" PRIMARY KEY ("tiebreaker_id","phase","round","user_id")
);

-- CreateIndex
CREATE UNIQUE INDEX "tiebreakers_competition_id_key" ON "tiebreakers"("competition_id");

-- CreateIndex
CREATE INDEX "tiebreakers_phase_deadline_idx" ON "tiebreakers"("phase", "deadline");

-- CreateIndex
CREATE UNIQUE INDEX "tiebreaker_options_tiebreaker_id_user_id_key" ON "tiebreaker_options"("tiebreaker_id", "user_id");

-- AddForeignKey
ALTER TABLE "tiebreakers" ADD CONSTRAINT "tiebreakers_competition_id_fkey" FOREIGN KEY ("competition_id") REFERENCES "competitions"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "tiebreaker_options" ADD CONSTRAINT "tiebreaker_options_tiebreaker_id_fkey" FOREIGN KEY ("tiebreaker_id") REFERENCES "tiebreakers"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "tiebreaker_votes" ADD CONSTRAINT "tiebreaker_votes_tiebreaker_id_fkey" FOREIGN KEY ("tiebreaker_id") REFERENCES "tiebreakers"("id") ON DELETE CASCADE ON UPDATE CASCADE;

