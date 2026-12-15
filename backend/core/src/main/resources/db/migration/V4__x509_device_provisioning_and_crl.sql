ALTER TABLE devices
    ADD COLUMN serial_number           VARCHAR(64)                 NOT NULL,
    ADD COLUMN model_code              VARCHAR(64)                 NOT NULL,
    ADD COLUMN cert_serial_number      VARCHAR(128)                NOT NULL,
    ADD COLUMN issuer_cert_serial      VARCHAR(128)                NOT NULL,
    ADD COLUMN cert_fingerprint_sha256 VARCHAR(64)                 NOT NULL,
    ADD COLUMN cert_not_after          TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    ADD COLUMN provisioned_at          TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE devices
    ADD CONSTRAINT uc_devices_serial_number UNIQUE (serial_number),
    ADD CONSTRAINT uc_devices_cert_serial_number UNIQUE (cert_serial_number);

CREATE INDEX idx_devices_issuer_cert_serial ON devices (issuer_cert_serial);

CREATE TABLE revoked_certificates
(
    cert_serial_number   VARCHAR(128)                NOT NULL,
    cert_level           VARCHAR(20)                 NOT NULL,
    device_serial_number VARCHAR(64),
    subject_dn           VARCHAR(255),
    reason               VARCHAR(255)                NOT NULL,
    revoked_by           BIGINT,
    revoked_at           TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_revoked_certificates PRIMARY KEY (cert_serial_number),
    CONSTRAINT chk_revoked_certificates_level CHECK (cert_level IN ('DEVICE', 'INTERMEDIATE_CA')),
    CONSTRAINT fk_revoked_certificates_on_revoked_by FOREIGN KEY (revoked_by) REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_revoked_certificates_device_sn ON revoked_certificates (device_serial_number);
CREATE INDEX idx_revoked_certificates_level ON revoked_certificates (cert_level);
