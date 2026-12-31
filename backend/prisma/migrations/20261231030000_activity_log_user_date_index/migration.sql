-- Most reads ask for one person's logs in a date range, whatever the metric.
CREATE INDEX "activity_logs_user_id_recorded_at_idx" ON "activity_logs"("user_id", "recorded_at");
