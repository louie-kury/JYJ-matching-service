-- CANDIDATE ONLY: DO NOT APPLY TO OPERATIONS until DBA review, a verified
-- restorable backup and writer quiescence are in place. MySQL 8.4 DDL commits
-- implicitly. A failed execution can leave a partial schema: STOP and use the
-- reviewed recovery plan; do not blindly rerun. This is not a deployment script.
--
-- Preflight guards below are deliberately strict for the observed legacy shape.
-- They are not a substitute for checking dependencies in other services.

DELIMITER //
CREATE PROCEDURE svc_matching.check_prod_migration_candidate()
BEGIN
    IF (SELECT COUNT(*) FROM information_schema.tables
        WHERE table_schema = 'svc_matching' AND table_name IN
        ('request_media', 'active_vet_assignment', 'connection_idempotency',
         'termination_action', 'termination_idempotency', 'migration_48_legacy_status')) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected existing migration table; stop for review';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = 'svc_matching'
        AND table_name = 'consultation_request' AND column_name IN ('idempotency_key','pet_name_snapshot')) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected existing request column; stop for review';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.table_constraints WHERE constraint_type='CHECK'
        AND ((table_schema='svc_matching' AND table_name='consultation_request' AND constraint_name='chk_request_status')
          OR (table_schema='svc_care' AND table_name='consultation' AND constraint_name='chk_consult_status')
          OR (table_schema='svc_care' AND table_name='video_session' AND constraint_name='chk_video_status')
          OR (table_schema='svc_care' AND table_name='chat_room' AND constraint_name='chk_chat_room_status'))) <> 4 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected status checks; stop for review';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema='svc_care'
        AND ((table_name='consultation' AND index_name='uk_consultation_request_uuid')
          OR (table_name='video_session' AND index_name='uk_video_consultation'))) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected existing unique index; stop for review';
    END IF;
    IF (SELECT COUNT(*) FROM svc_care.medical_subject c JOIN svc_matching.medical_subject m
        ON c.uuid=m.uuid AND c.name=m.name
        WHERE c.name IN ('내과','외과','피부과','안과','치과','기타')) <> 6 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Six medical subjects must match in both schemas';
    END IF;
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request
        WHERE status NOT IN ('MATCHING', 'ASSIGNED', 'CANCELLED', 'EXPIRED')) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unmapped request status; stop for review';
    END IF;
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request r
        LEFT JOIN svc_care.consultation c ON c.request_uuid = r.uuid
        WHERE r.status = 'ASSIGNED' AND (c.id IS NULL OR r.assigned_vet_uuid IS NULL
          OR r.assigned_hospital_uuid IS NULL OR r.assigned_at IS NULL
          OR NOT (r.caregiver_uuid <=> c.caregiver_uuid) OR NOT (r.pet_uuid <=> c.pet_uuid)
          OR NOT (r.assigned_vet_uuid <=> c.vet_uuid) OR NOT (r.assigned_hospital_uuid <=> c.hospital_uuid)
          OR NOT (r.channel <=> c.consult_type) OR NOT (r.is_emergency <=> c.is_emergency))) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Legacy assignment and consultation mismatch';
    END IF;
    -- Do not guess how unresolved legacy states, channels or subjects map.
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request r
        JOIN svc_care.consultation c ON c.request_uuid = r.uuid
        LEFT JOIN svc_care.medical_subject s ON s.uuid = r.medical_subject_uuid
        WHERE r.status = 'ASSIGNED' AND (r.channel NOT IN ('CHAT', 'VIDEO')
          OR c.status NOT IN ('READY', 'IN_PROGRESS', 'COMPLETED')
          OR s.id IS NULL OR NOT (c.medical_subject_id <=> s.id))) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unmapped consultation state, channel or subject';
    END IF;
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request r
        JOIN svc_care.consultation c ON c.request_uuid = r.uuid
        LEFT JOIN svc_care.video_session v ON v.consultation_id = c.id
        WHERE r.status='ASSIGNED' AND r.channel='VIDEO'
          AND c.status='IN_PROGRESS' AND v.id IS NULL) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Active video consultation has no session';
    END IF;
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request r
        JOIN svc_care.consultation c ON c.request_uuid = r.uuid
        LEFT JOIN svc_care.chat_room room ON room.consultation_id = c.id
        WHERE r.status='ASSIGNED' AND r.channel='CHAT'
          AND c.status='IN_PROGRESS' AND room.id IS NULL) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Active chat consultation has no room';
    END IF;
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request r
        LEFT JOIN svc_clinic.veterinarian v ON v.uuid = r.assigned_vet_uuid
        LEFT JOIN svc_clinic.hospital h ON h.uuid = r.assigned_hospital_uuid
        WHERE r.status = 'ASSIGNED' AND (v.id IS NULL OR h.id IS NULL)) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Assigned veterinarian or hospital is missing';
    END IF;
    -- Open legacy video sessions may be reused only if still open and compatible.
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request r
        JOIN svc_care.consultation c ON c.request_uuid = r.uuid
        JOIN svc_care.video_session v ON v.consultation_id = c.id
        WHERE r.status = 'ASSIGNED' AND r.channel = 'VIDEO'
          AND c.status IN ('READY', 'IN_PROGRESS')
          AND (v.provider <> 'LIVEKIT' OR v.ended_at IS NOT NULL
            OR v.room_key IS NULL OR TRIM(v.room_key) = ''
            OR NOT (v.status = 'READY' OR (v.status = 'LIVE' AND c.status = 'IN_PROGRESS')))) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Incompatible open video session';
    END IF;
    -- Existing OPEN chat rooms need a separate compatibility decision.
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request r
        JOIN svc_care.consultation c ON c.request_uuid = r.uuid
        JOIN svc_care.chat_room room ON room.consultation_id = c.id
        WHERE r.status = 'ASSIGNED' AND r.channel = 'CHAT'
          AND c.status IN ('READY', 'IN_PROGRESS') AND room.status <> 'READY') <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unmapped existing chat room status';
    END IF;
    IF (SELECT COUNT(*) FROM (SELECT request_uuid FROM svc_care.consultation
        WHERE request_uuid IS NOT NULL GROUP BY request_uuid HAVING COUNT(*) > 1) d) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Duplicate consultation request';
    END IF;
    IF (SELECT COUNT(*) FROM (SELECT consultation_id FROM svc_care.video_session
        GROUP BY consultation_id HAVING COUNT(*) > 1) d) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Duplicate video session';
    END IF;
    IF (SELECT COUNT(*) FROM (SELECT r.assigned_vet_uuid FROM svc_matching.consultation_request r
        JOIN svc_care.consultation c ON c.request_uuid = r.uuid
        WHERE r.status = 'ASSIGNED' AND c.status IN ('READY', 'IN_PROGRESS')
        GROUP BY r.assigned_vet_uuid HAVING COUNT(*) > 1) d) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Duplicate active veterinarian';
    END IF;
    IF (SELECT COUNT(*) FROM svc_matching.consultation_request r
        LEFT JOIN svc_care.medical_subject c ON c.uuid = r.medical_subject_uuid
        LEFT JOIN svc_matching.medical_subject m ON m.uuid = r.medical_subject_uuid
        WHERE c.uuid IS NULL OR m.uuid IS NULL) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Request subject UUID is not present in both schemas';
    END IF;
END//
DELIMITER ;
CALL svc_matching.check_prod_migration_candidate();
DROP PROCEDURE svc_matching.check_prod_migration_candidate;

-- Preserve values on old rows. New writes do not manufacture historical keys or
-- inferred locations. Confirm other consumers tolerate NULL before applying.
ALTER TABLE svc_matching.consultation_request
    ADD COLUMN idempotency_key VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs NULL,
    ADD COLUMN pet_name_snapshot VARCHAR(50) NULL,
    MODIFY geohash VARCHAR(12) NULL,
    MODIFY region VARCHAR(50) NULL,
    MODIFY si VARCHAR(50) NULL,
    MODIFY gu VARCHAR(50) NULL,
    DROP CHECK chk_request_status,
    ADD CONSTRAINT chk_request_status CHECK (status IN ('REQUESTED','MATCHING','ASSIGNED','MATCHED','EXPIRED','CANCELLED','NO_VET')),
    ADD UNIQUE KEY uk_caregiver_idempotency (caregiver_uuid, idempotency_key);

CREATE TABLE svc_matching.request_media (
    request_id BIGINT NOT NULL, media_uuid CHAR(36) NOT NULL,
    PRIMARY KEY (request_id, media_uuid),
    CONSTRAINT fk_request_media_request FOREIGN KEY (request_id) REFERENCES svc_matching.consultation_request(id)
) ENGINE=InnoDB;
CREATE TABLE svc_matching.active_vet_assignment (
    vet_uuid CHAR(36) NOT NULL PRIMARY KEY, request_uuid CHAR(36) NOT NULL UNIQUE
) ENGINE=InnoDB;
CREATE TABLE svc_matching.migration_48_legacy_status (
    request_uuid CHAR(36) NOT NULL PRIMARY KEY, original_status VARCHAR(20) NOT NULL
) ENGINE=InnoDB;
CREATE TABLE svc_matching.connection_idempotency (
    account_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (account_uuid, idempotency_key)
) ENGINE=InnoDB;
CREATE TABLE svc_matching.termination_action (
    action_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    consultation_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    requested_at DATETIME(6) NOT NULL, finished_at DATETIME(6) NOT NULL,
    PRIMARY KEY (action_uuid), UNIQUE KEY uk_termination_consultation (consultation_uuid)
) ENGINE=InnoDB;
CREATE TABLE svc_matching.termination_idempotency (
    account_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    consultation_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    action_uuid CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    PRIMARY KEY (account_uuid, idempotency_key),
    CONSTRAINT fk_termination_idempotency_action FOREIGN KEY (action_uuid)
      REFERENCES svc_matching.termination_action(action_uuid)
) ENGINE=InnoDB;
-- Preserve every existing shared-service status while allowing the current
-- matching service to create READY consultations, sessions, and chat rooms.
ALTER TABLE svc_care.consultation DROP CHECK chk_consult_status,
    ADD CONSTRAINT chk_consult_status CHECK (status IN ('REQUESTED','READY','IN_PROGRESS','COMPLETED','REJECTED'));
ALTER TABLE svc_care.video_session DROP CHECK chk_video_status,
    ADD CONSTRAINT chk_video_status CHECK (status IN ('CREATED','READY','LIVE','ENDED'));
ALTER TABLE svc_care.chat_room DROP CHECK chk_chat_room_status,
    ADD CONSTRAINT chk_chat_room_status CHECK (status IN ('OPEN','READY','CLOSED'));
ALTER TABLE svc_care.consultation ADD CONSTRAINT uk_consultation_request_uuid UNIQUE (request_uuid);
ALTER TABLE svc_care.video_session ADD CONSTRAINT uk_video_consultation UNIQUE (consultation_id);

-- Keep the original legacy state and reserve vets for consultations that are
-- still open. Do not alter consultation, room, session, offer or location data.
START TRANSACTION;
INSERT INTO svc_matching.migration_48_legacy_status (request_uuid, original_status)
SELECT uuid, status FROM svc_matching.consultation_request WHERE status = 'ASSIGNED';
INSERT INTO svc_matching.active_vet_assignment (vet_uuid, request_uuid)
SELECT r.assigned_vet_uuid, r.uuid FROM svc_matching.consultation_request r
JOIN svc_care.consultation c ON c.request_uuid = r.uuid
WHERE r.status = 'ASSIGNED' AND c.status IN ('READY', 'IN_PROGRESS');
UPDATE svc_matching.consultation_request SET status = 'MATCHED' WHERE status = 'ASSIGNED';
COMMIT;
