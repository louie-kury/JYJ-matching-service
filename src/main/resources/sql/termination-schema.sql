-- Apply manually only after verifying schema ownership, existing data, access and rollback.
-- These tables belong to svc_matching, on the same MySQL instance as svc_care.
CREATE TABLE svc_matching.termination_action (
    action_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    consultation_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    requested_at DATETIME(6) NOT NULL,
    finished_at DATETIME(6) NOT NULL,
    PRIMARY KEY (action_uuid),
    UNIQUE KEY uk_termination_consultation (consultation_uuid)
) ENGINE=InnoDB;

CREATE TABLE svc_matching.termination_idempotency (
    account_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    consultation_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    action_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    PRIMARY KEY (account_uuid, idempotency_key),
    CONSTRAINT fk_termination_idempotency_action FOREIGN KEY (action_uuid)
        REFERENCES svc_matching.termination_action (action_uuid)
) ENGINE=InnoDB;
