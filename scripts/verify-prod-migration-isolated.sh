#!/usr/bin/env bash
# Disposable local MySQL only. Never point this script at an existing database.
set -euo pipefail
cd "$(dirname "$0")/.."
test_tmp=$(mktemp -d)
container="matching-isolated-48-$(basename "$test_tmp")"
created=0
cleanup() {
  if [[ $created == 1 ]]; then docker rm -f "$container" >/dev/null 2>&1 || true; fi
  rm -rf "$test_tmp"
}
trap cleanup EXIT

docker run -d --name "$container" -p 127.0.0.1::3306 \
  -e MYSQL_ROOT_PASSWORD=isolated-test-only mysql:8.4.13 >/dev/null
created=1
mysql_test() { docker exec -i -e MYSQL_PWD=isolated-test-only "$container" mysql -uroot --batch "$@"; }
for _ in {1..60}; do
  if docker exec -e MYSQL_PWD=isolated-test-only "$container" mysqladmin -uroot ping >/dev/null 2>&1; then break; fi
  sleep 1
done
docker exec -e MYSQL_PWD=isolated-test-only "$container" mysqladmin -uroot ping >/dev/null
mysql_test < src/test/resources/prod-legacy-isolated-mysql.sql
migration=src/main/resources/sql/prod-schema-migration-candidate.sql
expect_guard() {
  local expected=$1
  if mysql_test < "$migration" >"$test_tmp/error" 2>&1; then
    echo "Expected migration guard: $expected" >&2; exit 1
  fi
  if ! rg -q -F "$expected" "$test_tmp/error"; then cat "$test_tmp/error" >&2; exit 1; fi
  if [[ $(mysql_test -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='svc_matching' AND table_name='active_vet_assignment'") != 0 ]]; then
    echo 'Guard failed after creating a migration table' >&2; exit 1
  fi
  mysql_test -e 'DROP PROCEDURE svc_matching.check_prod_migration_candidate'
}
mysql_test -e "UPDATE svc_care.consultation SET vet_uuid='00000000-0000-4000-8000-000000000099' WHERE id=1"
expect_guard 'Legacy assignment and consultation mismatch'
mysql_test -e "UPDATE svc_care.consultation SET vet_uuid='00000000-0000-4000-8000-000000000005' WHERE id=1; UPDATE svc_care.video_session SET ended_at='2026-01-02' WHERE id=1"
expect_guard 'Incompatible open video session'
mysql_test -e "UPDATE svc_care.video_session SET ended_at=NULL WHERE id=1; DELETE FROM svc_matching.medical_subject WHERE name='치과'"
expect_guard 'Six medical subjects must match in both schemas'
mysql_test -e "INSERT INTO svc_matching.medical_subject (id,uuid,name) SELECT id,uuid,name FROM svc_care.medical_subject WHERE name='치과'"
mysql_test -e "UPDATE svc_clinic.veterinarian SET uuid='10000000-0000-4000-8000-000000000099' WHERE id=1"
expect_guard 'Assigned veterinarian or hospital is missing'
mysql_test -e "UPDATE svc_clinic.veterinarian SET uuid='00000000-0000-4000-8000-000000000005' WHERE id=1"
mysql_test -e "INSERT INTO svc_matching.consultation_request (id,uuid,caregiver_uuid,pet_uuid,medical_subject_uuid,channel,is_emergency,status,origin_lat,origin_lng,geohash,region,si,gu,search_radius_m,requested_at,expire_at,assigned_vet_uuid,assigned_hospital_uuid,assigned_at) SELECT 2,'10000000-0000-4000-8000-000000000002',caregiver_uuid,pet_uuid,medical_subject_uuid,channel,is_emergency,status,origin_lat,origin_lng,geohash,region,si,gu,search_radius_m,requested_at,expire_at,assigned_vet_uuid,assigned_hospital_uuid,assigned_at FROM svc_matching.consultation_request WHERE id=1; INSERT INTO svc_care.consultation (id,uuid,request_uuid,caregiver_uuid,pet_uuid,vet_uuid,hospital_uuid,medical_subject_id,status,consult_type,is_emergency,created_at) SELECT 2,'10000000-0000-4000-8000-000000000008','10000000-0000-4000-8000-000000000002',caregiver_uuid,pet_uuid,vet_uuid,hospital_uuid,medical_subject_id,status,consult_type,is_emergency,created_at FROM svc_care.consultation WHERE id=1; INSERT INTO svc_care.video_session (id,uuid,consultation_id,provider,room_key,status) VALUES (2,'10000000-0000-4000-8000-000000000009',2,'LIVEKIT','synthetic-room-2','LIVE')"
expect_guard 'Duplicate active veterinarian'
mysql_test -e 'DELETE FROM svc_care.video_session WHERE id=2; DELETE FROM svc_care.consultation WHERE id=2; DELETE FROM svc_matching.consultation_request WHERE id=2'
mysql_test < "$migration"
port=$(docker port "$container" 3306/tcp)
port=${port##*:}
I48_ISOLATED_MYSQL_URL="jdbc:mysql://127.0.0.1:$port/svc_matching?allowPublicKeyRetrieval=true&useSSL=false" \
  ./gradlew test --tests '*LegacyProductionCompatibilityIntegrationTest' --no-daemon
