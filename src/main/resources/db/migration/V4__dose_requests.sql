-- The app sends the same id when it repeats a request whose answer got lost, so one dose is never logged twice.
ALTER TABLE medicine_doses ADD COLUMN request_id VARCHAR(64);
