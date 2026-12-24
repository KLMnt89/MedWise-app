-- Before device keys everyone shared one user. Marks it if it holds real records, so that on a private
-- server the first device can take them over (see CurrentUserService).
ALTER TABLE users ADD COLUMN has_old_records BOOLEAN DEFAULT FALSE NOT NULL;

UPDATE users SET has_old_records = TRUE
WHERE device_key_hash IS NULL
  AND (EXISTS (SELECT 1 FROM medicines m WHERE m.user_id = users.id AND m.source <> 'DEMO')
    OR EXISTS (SELECT 1 FROM blood_reports b WHERE b.user_id = users.id AND b.source <> 'DEMO')
    OR EXISTS (SELECT 1 FROM water_checks w WHERE w.user_id = users.id AND w.source <> 'DEMO'));

-- A photo can no longer be called safe, and LOCAL_FALLBACK rows say only that the AI was unavailable.
-- A "caution" from the AI stays: it saw something.
UPDATE water_checks SET verdict = 'inconclusive' WHERE ph IS NULL AND tds IS NULL AND chlorine IS NULL
  AND (verdict = 'safe' OR source = 'LOCAL_FALLBACK');
