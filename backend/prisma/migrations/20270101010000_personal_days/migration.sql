ALTER TABLE "users" ADD COLUMN "timezone" TEXT;
ALTER TABLE "activity_logs" ADD COLUMN "local_date" TEXT;
ALTER TABLE "competitions" ADD COLUMN "start_date" TEXT, ADD COLUMN "end_date" TEXT;
ALTER TABLE "competition_participants" ADD COLUMN "closed_through" TEXT, ADD COLUMN "skipped_dates" TEXT[] NOT NULL DEFAULT '{}';
ALTER TABLE "tiebreakers" ADD COLUMN "play_date" TEXT;
