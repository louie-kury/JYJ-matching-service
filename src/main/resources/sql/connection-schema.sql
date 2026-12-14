-- Manual preparation only. Review existing data and permissions before applying.
-- Must return zero rows; resolve duplicates separately, never delete data automatically.
SELECT request_uuid, COUNT(*) AS row_count FROM svc_care.consultation
WHERE request_uuid IS NOT NULL GROUP BY request_uuid HAVING COUNT(*) > 1;
SELECT consultation_id, COUNT(*) AS row_count FROM svc_care.video_session
GROUP BY consultation_id HAVING COUNT(*) > 1;

CREATE TABLE svc_matching.connection_idempotency (
    account_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (account_uuid, idempotency_key)
) ENGINE=InnoDB;

ALTER TABLE svc_care.consultation ADD CONSTRAINT uk_consultation_request_uuid UNIQUE (request_uuid);
ALTER TABLE svc_care.video_session ADD CONSTRAINT uk_video_consultation UNIQUE (consultation_id);
