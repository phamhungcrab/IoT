ALTER TABLE refresh_tokens
    DROP CONSTRAINT IF EXISTS fk_refresh_tokens_on_user,
    ADD CONSTRAINT fk_refresh_tokens_on_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;

ALTER TABLE home_members
    DROP CONSTRAINT IF EXISTS fk_home_members_on_home,
    ADD CONSTRAINT fk_home_members_on_home
        FOREIGN KEY (home_id) REFERENCES homes (id) ON DELETE CASCADE;

ALTER TABLE home_members
    DROP CONSTRAINT IF EXISTS fk_home_members_on_user,
    ADD CONSTRAINT fk_home_members_on_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;

ALTER TABLE rooms
    DROP CONSTRAINT IF EXISTS fk_rooms_on_home,
    ADD CONSTRAINT fk_rooms_on_home
        FOREIGN KEY (home_id) REFERENCES homes (id) ON DELETE CASCADE;

ALTER TABLE devices
    DROP CONSTRAINT IF EXISTS fk_devices_on_home,
    ADD CONSTRAINT fk_devices_on_home
        FOREIGN KEY (home_id) REFERENCES homes (id) ON DELETE CASCADE;

ALTER TABLE devices
    DROP CONSTRAINT IF EXISTS fk_devices_on_room,
    ADD CONSTRAINT fk_devices_on_room
        FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE SET NULL;

ALTER TABLE device_latest_state
    DROP CONSTRAINT IF EXISTS fk_device_latest_state_on_device,
    ADD CONSTRAINT fk_device_latest_state_on_device
        FOREIGN KEY (device_id) REFERENCES devices (id) ON DELETE CASCADE;

ALTER TABLE telemetry_records
    DROP CONSTRAINT IF EXISTS fk_telemetry_records_on_device,
    ADD CONSTRAINT fk_telemetry_records_on_device
        FOREIGN KEY (device_id) REFERENCES devices (id) ON DELETE CASCADE;

ALTER TABLE automation_configs
    DROP CONSTRAINT IF EXISTS fk_automation_configs_on_home,
    ADD CONSTRAINT fk_automation_configs_on_home
        FOREIGN KEY (home_id) REFERENCES homes (id) ON DELETE CASCADE;

ALTER TABLE automation_configs
    DROP CONSTRAINT IF EXISTS fk_automation_configs_on_updated_by,
    ADD CONSTRAINT fk_automation_configs_on_updated_by
        FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL;

ALTER TABLE control_logs
    DROP CONSTRAINT IF EXISTS fk_control_logs_on_device,
    ADD CONSTRAINT fk_control_logs_on_device
        FOREIGN KEY (device_id) REFERENCES devices (id) ON DELETE CASCADE;

ALTER TABLE control_logs
    DROP CONSTRAINT IF EXISTS fk_control_logs_on_user,
    ADD CONSTRAINT fk_control_logs_on_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL;

ALTER TABLE security_alerts
    DROP CONSTRAINT IF EXISTS fk_security_alerts_on_home,
    ADD CONSTRAINT fk_security_alerts_on_home
        FOREIGN KEY (home_id) REFERENCES homes (id) ON DELETE CASCADE;

ALTER TABLE security_alerts
    DROP CONSTRAINT IF EXISTS fk_security_alerts_on_device,
    ADD CONSTRAINT fk_security_alerts_on_device
        FOREIGN KEY (device_id) REFERENCES devices (id) ON DELETE SET NULL;

ALTER TABLE security_alerts
    DROP CONSTRAINT IF EXISTS fk_security_alerts_on_acknowledged_by,
    ADD CONSTRAINT fk_security_alerts_on_acknowledged_by
        FOREIGN KEY (acknowledged_by) REFERENCES users (id) ON DELETE SET NULL;

-- 2. Performance Indexes
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user_id
    ON refresh_tokens (user_id);

CREATE INDEX IF NOT EXISTS idx_home_members_user_home
    ON home_members (user_id, home_id);

CREATE INDEX IF NOT EXISTS idx_rooms_home_id
    ON rooms (home_id);

CREATE INDEX IF NOT EXISTS idx_devices_home_id
    ON devices (home_id);

CREATE INDEX IF NOT EXISTS idx_devices_tb_device_name
    ON devices (tb_device_name);

CREATE INDEX IF NOT EXISTS idx_telemetry_device_metric_ts
    ON telemetry_records (device_id, metric_key, ts DESC);

CREATE INDEX IF NOT EXISTS idx_telemetry_device_ts
    ON telemetry_records (device_id, ts DESC);

CREATE INDEX IF NOT EXISTS idx_control_logs_device_created
    ON control_logs (device_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_security_alerts_home_created
    ON security_alerts (home_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_security_alerts_unack
    ON security_alerts (home_id, acknowledged)
    WHERE acknowledged = FALSE;
