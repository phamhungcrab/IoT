ALTER TABLE rooms
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITHOUT TIME ZONE;

UPDATE rooms
SET updated_at = created_at
WHERE updated_at IS NULL;

ALTER TABLE rooms
    ALTER COLUMN updated_at SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_rooms_home_lower_name
    ON rooms (home_id, LOWER(name));
