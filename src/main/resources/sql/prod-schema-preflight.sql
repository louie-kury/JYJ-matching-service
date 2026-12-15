-- Read-only production preflight. Run on the target MySQL instance before any migration.
-- Outputs counts and metadata only; no customer identifiers or record contents.
-- Nonzero missing/mismatch/duplicate counts must be investigated; do not set
-- MATCHING_PROD_DB_SCHEMA_READY based on this script alone.

SELECT VERSION() AS mysql_version;

WITH expected AS (
    SELECT 'svc_matching' AS schema_name, 'consultation_request' AS table_name UNION ALL
    SELECT 'svc_matching', 'medical_subject' UNION ALL
    SELECT 'svc_matching', 'request_media' UNION ALL
    SELECT 'svc_matching', 'match_wave' UNION ALL
    SELECT 'svc_matching', 'match_offer' UNION ALL
    SELECT 'svc_matching', 'active_vet_assignment' UNION ALL
    SELECT 'svc_matching', 'connection_idempotency' UNION ALL
    SELECT 'svc_matching', 'termination_action' UNION ALL
    SELECT 'svc_matching', 'termination_idempotency' UNION ALL
    SELECT 'svc_care', 'medical_subject' UNION ALL
    SELECT 'svc_care', 'consultation' UNION ALL
    SELECT 'svc_care', 'video_session' UNION ALL
    SELECT 'svc_care', 'chat_room' UNION ALL
    SELECT 'svc_clinic', 'veterinarian' UNION ALL
    SELECT 'svc_clinic', 'hospital' UNION ALL
    SELECT 'svc_clinic', 'vet_hospital_affiliation' UNION ALL
    SELECT 'svc_clinic', 'vet_duty_session'
)
SELECT e.schema_name, e.table_name
FROM expected e LEFT JOIN information_schema.tables t
  ON t.table_schema = e.schema_name AND t.table_name = e.table_name
WHERE t.table_name IS NULL ORDER BY e.schema_name, e.table_name;

WITH expected AS (
    SELECT 'idempotency_key' AS column_name UNION ALL
    SELECT 'pet_name_snapshot'
)
SELECT e.column_name
FROM expected e LEFT JOIN information_schema.columns c
  ON c.table_schema = 'svc_matching' AND c.table_name = 'consultation_request'
 AND c.column_name = e.column_name
WHERE c.column_name IS NULL ORDER BY e.column_name;

-- Existing non-current statuses require explicit mapping and preservation.
SELECT status, COUNT(*) AS request_count
FROM svc_matching.consultation_request GROUP BY status ORDER BY status;

-- Observe legacy open video-session state without exposing room keys or IDs.
SELECT c.status AS consultation_status, v.provider, v.status AS video_status,
       CASE WHEN v.id IS NULL THEN 'NO_SESSION'
            WHEN v.ended_at IS NULL THEN 'NO_END_TIME' ELSE 'END_TIME_PRESENT' END AS end_time_state,
       COUNT(*) AS session_count
FROM svc_matching.consultation_request r
JOIN svc_care.consultation c ON c.request_uuid = r.uuid
LEFT JOIN svc_care.video_session v ON v.consultation_id = c.id
WHERE r.status = 'ASSIGNED' AND r.channel = 'VIDEO'
GROUP BY c.status, v.provider, v.status,
         CASE WHEN v.id IS NULL THEN 'NO_SESSION'
              WHEN v.ended_at IS NULL THEN 'NO_END_TIME' ELSE 'END_TIME_PRESENT' END;

-- Legacy assignments must not be silently mapped if their consultation differs.
SELECT COUNT(*) AS legacy_assignment_mismatch_count
FROM svc_matching.consultation_request r
LEFT JOIN svc_care.consultation c ON c.request_uuid = r.uuid
WHERE r.status = 'ASSIGNED'
  AND (c.id IS NULL OR NOT (r.caregiver_uuid <=> c.caregiver_uuid)
    OR NOT (r.pet_uuid <=> c.pet_uuid)
    OR NOT (r.assigned_vet_uuid <=> c.vet_uuid)
    OR NOT (r.assigned_hospital_uuid <=> c.hospital_uuid)
    OR NOT (r.channel <=> c.consult_type)
    OR NOT (r.is_emergency <=> c.is_emergency));

-- Multiple legacy requests for the same vet cannot be migrated into a unique
-- active assignment without first determining which consultations remain open.
SELECT COUNT(*) AS duplicate_legacy_vet_count FROM (
    SELECT assigned_vet_uuid FROM svc_matching.consultation_request
    WHERE status = 'ASSIGNED' AND assigned_vet_uuid IS NOT NULL
    GROUP BY assigned_vet_uuid HAVING COUNT(*) > 1
) duplicates;

SELECT COUNT(*) AS duplicate_consultation_request_count FROM (
    SELECT request_uuid FROM svc_care.consultation
    WHERE request_uuid IS NOT NULL GROUP BY request_uuid HAVING COUNT(*) > 1
) duplicates;
SELECT COUNT(*) AS duplicate_video_consultation_count FROM (
    SELECT consultation_id FROM svc_care.video_session
    GROUP BY consultation_id HAVING COUNT(*) > 1
) duplicates;

SELECT care.name,
       CASE WHEN matching.uuid = care.uuid THEN 'MATCH'
            WHEN matching.uuid IS NULL THEN 'MISSING'
            ELSE 'DIFFERENT' END AS uuid_consistency
FROM svc_care.medical_subject care
LEFT JOIN svc_matching.medical_subject matching ON matching.name = care.name
WHERE care.name IN ('내과', '외과', '피부과', '안과', '치과', '기타')
ORDER BY care.name;

-- Check all names, including those absent from the care table.
SELECT COUNT(*) AS care_subject_count FROM svc_care.medical_subject
WHERE name IN ('내과', '외과', '피부과', '안과', '치과', '기타');

-- Shared care status constraints must be reviewed with their owner before DDL.
SELECT tc.table_name, tc.constraint_name, cc.check_clause
FROM information_schema.check_constraints cc
JOIN information_schema.table_constraints tc
  ON tc.constraint_schema = cc.constraint_schema AND tc.constraint_name = cc.constraint_name
WHERE tc.table_schema = 'svc_care'
  AND ((tc.table_name = 'consultation' AND tc.constraint_name = 'chk_consult_status')
    OR (tc.table_name = 'video_session' AND tc.constraint_name = 'chk_video_status')
    OR (tc.table_name = 'chat_room' AND tc.constraint_name = 'chk_chat_room_status'))
ORDER BY tc.table_name;

SELECT cc.check_clause
FROM information_schema.check_constraints cc
JOIN information_schema.table_constraints tc
  ON tc.constraint_schema = cc.constraint_schema AND tc.constraint_name = cc.constraint_name
WHERE tc.table_schema = 'svc_matching' AND tc.table_name = 'consultation_request'
  AND tc.constraint_name = 'chk_request_status';
