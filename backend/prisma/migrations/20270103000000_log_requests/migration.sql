-- CreateEnum
CREATE TYPE "LogRequestStatus" AS ENUM ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN');

-- CreateTable
CREATE TABLE "log_requests" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "competition_id" UUID NOT NULL,
    "metric_type" "MetricType" NOT NULL,
    "value" DOUBLE PRECISION NOT NULL,
    "metadata" JSONB,
    "recorded_at" TIMESTAMP(3) NOT NULL,
    "local_date" TEXT NOT NULL,
    "note" TEXT,
    "status" "LogRequestStatus" NOT NULL DEFAULT 'PENDING',
    "voter_ids" UUID[],
    "closes_at" TIMESTAMP(3) NOT NULL,
    "created_at" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "log_requests_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "log_votes" (
    "request_id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "approve" BOOLEAN NOT NULL,
    "updated_at" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "log_votes_pkey" PRIMARY KEY ("request_id","user_id")
);

-- CreateIndex
CREATE INDEX "log_requests_status_closes_at_idx" ON "log_requests"("status", "closes_at");

-- CreateIndex
CREATE INDEX "log_requests_competition_id_status_idx" ON "log_requests"("competition_id", "status");

-- CreateIndex
CREATE INDEX "log_requests_user_id_created_at_idx" ON "log_requests"("user_id", "created_at");

-- AddForeignKey
ALTER TABLE "log_requests" ADD CONSTRAINT "log_requests_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "log_requests" ADD CONSTRAINT "log_requests_competition_id_fkey" FOREIGN KEY ("competition_id") REFERENCES "competitions"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "log_votes" ADD CONSTRAINT "log_votes_request_id_fkey" FOREIGN KEY ("request_id") REFERENCES "log_requests"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "log_votes" ADD CONSTRAINT "log_votes_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

