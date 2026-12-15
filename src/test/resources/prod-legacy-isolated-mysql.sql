-- Isolated test fixture: schema only from observed structure; all rows below are synthetic.
CREATE DATABASE svc_matching;
CREATE DATABASE svc_care;
CREATE DATABASE svc_clinic;
SET FOREIGN_KEY_CHECKS=0;
USE svc_matching;
CREATE TABLE `consultation_request` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `caregiver_uuid` char(36) NOT NULL,
  `pet_uuid` char(36) NOT NULL,
  `medical_subject_uuid` char(36) NOT NULL,
  `channel` varchar(20) NOT NULL,
  `is_emergency` tinyint(1) NOT NULL,
  `status` varchar(20) NOT NULL,
  `origin_lat` decimal(9,6) NOT NULL,
  `origin_lng` decimal(9,6) NOT NULL,
  `geohash` varchar(12) NOT NULL,
  `region` varchar(50) NOT NULL,
  `si` varchar(50) NOT NULL,
  `gu` varchar(50) NOT NULL,
  `search_radius_m` int NOT NULL,
  `symptom_memo` varchar(200) DEFAULT NULL,
  `requested_at` datetime NOT NULL,
  `expire_at` datetime NOT NULL,
  `assigned_vet_uuid` char(36) DEFAULT NULL,
  `assigned_hospital_uuid` char(36) DEFAULT NULL,
  `assigned_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_request_uuid` (`uuid`),
  KEY `idx_request_status_at` (`status`,`requested_at`),
  KEY `idx_request_region` (`region`,`status`,`is_emergency`,`requested_at`),
  KEY `idx_request_caregiver` (`caregiver_uuid`,`requested_at`),
  KEY `idx_request_geo` (`origin_lat`,`origin_lng`),
  CONSTRAINT `chk_request_channel` CHECK ((`channel` in (_utf8mb4'CHAT',_utf8mb4'VIDEO',_utf8mb4'BOTH'))),
  CONSTRAINT `chk_request_status` CHECK ((`status` in (_utf8mb4'REQUESTED',_utf8mb4'MATCHING',_utf8mb4'ASSIGNED',_utf8mb4'EXPIRED',_utf8mb4'CANCELLED',_utf8mb4'NO_VET')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='보호자 호출. 택시 호출에 해당. 실시간 후보 검색은 Mongo 2dsphere';
CREATE TABLE `match_offer` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `request_id` bigint NOT NULL,
  `wave_id` bigint NOT NULL,
  `vet_uuid` char(36) NOT NULL,
  `hospital_uuid` char(36) NOT NULL,
  `distance_m` int NOT NULL,
  `score` decimal(6,2) NOT NULL,
  `status` varchar(20) NOT NULL,
  `offered_at` datetime NOT NULL,
  `respond_by` datetime NOT NULL,
  `responded_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_offer_uuid` (`uuid`),
  UNIQUE KEY `uk_offer_vet` (`request_id`,`vet_uuid`),
  KEY `idx_offer_inbox` (`vet_uuid`,`status`,`offered_at`),
  KEY `idx_offer_request` (`request_id`,`status`),
  KEY `fk_offer_wave` (`wave_id`),
  CONSTRAINT `fk_offer_request` FOREIGN KEY (`request_id`) REFERENCES `consultation_request` (`id`),
  CONSTRAINT `fk_offer_wave` FOREIGN KEY (`wave_id`) REFERENCES `match_wave` (`id`),
  CONSTRAINT `chk_offer_status` CHECK ((`status` in (_utf8mb4'OFFERED',_utf8mb4'ACCEPTED',_utf8mb4'DECLINED',_utf8mb4'EXPIRED',_utf8mb4'SUPERSEDED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='수의사 앱에 뜨는 콜 카드. 한 명이 수락하면 나머지는 SUPERSEDED';
CREATE TABLE `match_wave` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `request_id` bigint NOT NULL,
  `wave_no` int NOT NULL,
  `radius_m` int NOT NULL,
  `started_at` datetime NOT NULL,
  `finished_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wave_uuid` (`uuid`),
  UNIQUE KEY `uk_wave_no` (`request_id`,`wave_no`),
  CONSTRAINT `fk_wave_request` FOREIGN KEY (`request_id`) REFERENCES `consultation_request` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='반경을 넓혀 가며 다시 부르는 차수';
CREATE TABLE `request_symptom` (
  `request_id` bigint NOT NULL,
  `symptom_uuid` char(36) NOT NULL,
  PRIMARY KEY (`request_id`,`symptom_uuid`),
  KEY `idx_request_symptom` (`symptom_uuid`,`request_id`),
  CONSTRAINT `fk_request_symptom_request` FOREIGN KEY (`request_id`) REFERENCES `consultation_request` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='호출-증상. symptom_uuid 는 care 값';
CREATE TABLE `outbox` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `event_id` char(36) NOT NULL,
  `event_type` varchar(100) NOT NULL,
  `aggregate_uuid` char(36) NOT NULL,
  `payload` json NOT NULL,
  `occurred_at` datetime(6) NOT NULL,
  `published_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_outbox_event` (`event_id`),
  KEY `idx_outbox_unpublished` (`published_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='matching 아웃박스. 토픽 matching.request.v1, matching.offer.v1';
CREATE TABLE `medical_subject` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `name` varchar(100) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_medical_subject_uuid` (`uuid`),
  UNIQUE KEY `uk_medical_subject_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
USE svc_care;
CREATE TABLE `medical_subject` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `name` varchar(100) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_subject_uuid` (`uuid`),
  UNIQUE KEY `uk_subject_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='진료과목';
CREATE TABLE `consultation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `request_uuid` char(36) DEFAULT NULL COMMENT 'matching 호출 uuid',
  `caregiver_uuid` char(36) NOT NULL,
  `pet_uuid` char(36) NOT NULL,
  `vet_uuid` char(36) DEFAULT NULL,
  `hospital_uuid` char(36) DEFAULT NULL COMMENT '배정 병원 uuid',
  `medical_subject_id` bigint NOT NULL,
  `status` varchar(20) NOT NULL,
  `consult_type` varchar(20) NOT NULL,
  `is_emergency` tinyint(1) NOT NULL,
  `content` text,
  `clinical_note` text,
  `summary` text,
  `recommendation` varchar(255) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  `accepted_at` datetime DEFAULT NULL,
  `completed_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_consultation_uuid` (`uuid`),
  KEY `idx_consult_status_created` (`status`,`created_at`),
  KEY `idx_consult_vet_status` (`vet_uuid`,`status`,`created_at`),
  KEY `idx_consult_caregiver_created` (`caregiver_uuid`,`created_at`),
  KEY `idx_consult_pet_created` (`pet_uuid`,`created_at`),
  KEY `idx_consult_emergency_status` (`is_emergency`,`status`,`created_at`),
  KEY `fk_consult_subject` (`medical_subject_id`),
  KEY `idx_consult_request` (`request_uuid`),
  KEY `idx_consult_hospital` (`hospital_uuid`,`status`),
  CONSTRAINT `fk_consult_subject` FOREIGN KEY (`medical_subject_id`) REFERENCES `medical_subject` (`id`),
  CONSTRAINT `chk_consult_status` CHECK ((`status` in (_utf8mb4'REQUESTED',_utf8mb4'IN_PROGRESS',_utf8mb4'COMPLETED',_utf8mb4'REJECTED'))),
  CONSTRAINT `chk_consult_type` CHECK ((`consult_type` in (_utf8mb4'CHAT',_utf8mb4'CALL',_utf8mb4'VIDEO')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='실시간상담. 보호자/펫/수의사 uuid 는 값';
CREATE TABLE `video_session` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `consultation_id` bigint NOT NULL,
  `provider` varchar(20) NOT NULL,
  `room_key` varchar(80) NOT NULL,
  `status` varchar(20) NOT NULL,
  `started_at` datetime DEFAULT NULL,
  `ended_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_video_uuid` (`uuid`),
  UNIQUE KEY `uk_video_room` (`room_key`),
  KEY `idx_video_consult` (`consultation_id`,`status`),
  CONSTRAINT `fk_video_consult` FOREIGN KEY (`consultation_id`) REFERENCES `consultation` (`id`),
  CONSTRAINT `chk_video_provider` CHECK ((`provider` in (_utf8mb4'LIVEKIT',_utf8mb4'WEBRTC'))),
  CONSTRAINT `chk_video_status` CHECK ((`status` in (_utf8mb4'CREATED',_utf8mb4'LIVE',_utf8mb4'ENDED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='화상 방 메타. 입장 품질 로그는 MongoDB video_events';
CREATE TABLE `chat_room` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `consultation_id` bigint NOT NULL,
  `status` varchar(20) NOT NULL,
  `created_at` datetime NOT NULL,
  `closed_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chat_room_uuid` (`uuid`),
  UNIQUE KEY `uk_chat_room_consult` (`consultation_id`),
  CONSTRAINT `fk_chat_room_consult` FOREIGN KEY (`consultation_id`) REFERENCES `consultation` (`id`),
  CONSTRAINT `chk_chat_room_status` CHECK ((`status` in (_utf8mb4'OPEN',_utf8mb4'CLOSED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='채팅 방 메타. 메시지 본문은 MongoDB chat_messages';
USE svc_clinic;
CREATE TABLE `veterinarian` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `uuid` char(36) NOT NULL,
  `account_uuid` char(36) NOT NULL,
  `name` varchar(50) NOT NULL,
  `major` varchar(100) NOT NULL,
  `specialty` varchar(100) NOT NULL,
  `license_no` varchar(100) NOT NULL,
  `is_available` tinyint(1) NOT NULL,
  `status` varchar(20) NOT NULL,
  `status_reason` varchar(255) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  `updated_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_vet_uuid` (`uuid`),
  UNIQUE KEY `uk_vet_account` (`account_uuid`),
  UNIQUE KEY `uk_vet_license` (`license_no`),
  KEY `idx_vet_status_available` (`status`,`is_available`,`name`),
  CONSTRAINT `chk_vet_status` CHECK ((`status` in (_utf8mb4'ACTIVE',_utf8mb4'SUSPENDED',_utf8mb4'RESTRICTED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='수의사. 병원 키는 두지 않는다';
-- Minimal synthetic hospital reference required by the migration guard.
CREATE TABLE svc_clinic.hospital (id BIGINT NOT NULL PRIMARY KEY, uuid CHAR(36) NOT NULL UNIQUE);
INSERT INTO svc_clinic.hospital (id,uuid) VALUES (1,'00000000-0000-4000-8000-000000000006');
SET FOREIGN_KEY_CHECKS=1;
INSERT INTO svc_care.medical_subject (id,uuid,name) VALUES (1,'00000000-0000-4000-8000-000000000001','내과');
INSERT INTO svc_matching.medical_subject (id,uuid,name) VALUES (1,'00000000-0000-4000-8000-000000000001','내과');
INSERT INTO svc_care.medical_subject (id,uuid,name) VALUES (2,'10000000-0000-4000-8000-000000000002','외과'),(3,'10000000-0000-4000-8000-000000000003','피부과'),(4,'10000000-0000-4000-8000-000000000004','안과'),(5,'10000000-0000-4000-8000-000000000005','치과'),(6,'10000000-0000-4000-8000-000000000006','기타');
INSERT INTO svc_matching.medical_subject (id,uuid,name) SELECT id,uuid,name FROM svc_care.medical_subject WHERE id>1;
INSERT INTO svc_clinic.veterinarian (id,uuid,account_uuid,name,major,specialty,license_no,is_available,status,created_at,updated_at) VALUES (1,'00000000-0000-4000-8000-000000000005','00000000-0000-4000-8000-000000000007','Test Vet','Test','Test','test-license',1,'ACTIVE','2026-01-01','2026-01-01');
INSERT INTO svc_matching.consultation_request (id,uuid,caregiver_uuid,pet_uuid,medical_subject_uuid,channel,is_emergency,status,origin_lat,origin_lng,geohash,region,si,gu,search_radius_m,requested_at,expire_at,assigned_vet_uuid,assigned_hospital_uuid,assigned_at) VALUES (1,'00000000-0000-4000-8000-000000000002','00000000-0000-4000-8000-000000000003','00000000-0000-4000-8000-000000000004','00000000-0000-4000-8000-000000000001','VIDEO',0,'ASSIGNED',37.1,127.1,'storedhash','storedregion','storedcity','storedgu',500,'2026-01-01','2026-01-02','00000000-0000-4000-8000-000000000005','00000000-0000-4000-8000-000000000006','2026-01-01');
INSERT INTO svc_care.consultation (id,uuid,request_uuid,caregiver_uuid,pet_uuid,vet_uuid,hospital_uuid,medical_subject_id,status,consult_type,is_emergency,created_at) VALUES (1,'00000000-0000-4000-8000-000000000008','00000000-0000-4000-8000-000000000002','00000000-0000-4000-8000-000000000003','00000000-0000-4000-8000-000000000004','00000000-0000-4000-8000-000000000005','00000000-0000-4000-8000-000000000006',1,'IN_PROGRESS','VIDEO',0,'2026-01-01');
INSERT INTO svc_care.video_session (id,uuid,consultation_id,provider,room_key,status,started_at) VALUES (1,'00000000-0000-4000-8000-000000000009',1,'LIVEKIT','synthetic-room','LIVE','2026-01-01');
INSERT INTO svc_care.chat_room (id,uuid,consultation_id,status,created_at) VALUES (1,'00000000-0000-4000-8000-000000000010',1,'OPEN','2026-01-01');
INSERT INTO svc_matching.match_wave (id,uuid,request_id,wave_no,radius_m,started_at) VALUES (1,'00000000-0000-4000-8000-000000000011',1,1,500,'2026-01-01');
INSERT INTO svc_matching.match_offer (id,uuid,request_id,wave_id,vet_uuid,hospital_uuid,distance_m,score,status,offered_at,respond_by,responded_at) VALUES (1,'00000000-0000-4000-8000-000000000012',1,1,'00000000-0000-4000-8000-000000000005','00000000-0000-4000-8000-000000000006',10,1,'ACCEPTED','2026-01-01','2026-01-02','2026-01-01');
INSERT INTO svc_matching.request_symptom (request_id,symptom_uuid) VALUES (1,'00000000-0000-4000-8000-000000000013');
INSERT INTO svc_matching.outbox (id,event_id,event_type,aggregate_uuid,payload,occurred_at) VALUES (1,'00000000-0000-4000-8000-000000000014','test-event','00000000-0000-4000-8000-000000000002','{"synthetic":true}','2026-01-01');
