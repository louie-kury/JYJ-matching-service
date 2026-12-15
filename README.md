# matching-service

매칭 서비스의 기본 Spring Boot 프로젝트입니다.

## 실행

Java 17과 MySQL이 필요합니다. 데이터베이스를 미리 만든 뒤 다음 환경 변수를 설정합니다.

- `MYSQL_URL`: MySQL JDBC 접속 주소
- `MYSQL_USERNAME`: DB 사용자 이름
- `MYSQL_PASSWORD`: DB 비밀번호

```bash
./gradlew bootRun
```

기본 포트는 8080입니다. 서비스는 DB 스키마를 생성하거나 변경하지 않습니다. 실행 전에 현재 엔티티에 맞는 `consultation_request`, `request_media`, `medical_subject` 테이블과 제약 조건을 외부에서 준비해야 합니다. Hibernate는 실행 시 스키마가 엔티티와 호환되는지 검증합니다. 진료과목 목록을 사용하려면 진료과목 초기 데이터도 미리 준비해야 합니다.

서비스 검색에는 Eureka 클라이언트를 사용합니다. `EUREKA_SERVER_URL`로 Eureka 서버 주소를 설정하며, 생략하면 `http://192.168.10.137:8761/eureka/`를 사용합니다. `EUREKA_PREFER_IP_ADDRESS`는 IP 주소 우선 등록 여부이며 기본값은 `true`입니다. 실제 Eureka 등록 및 Gateway를 통한 호출은 아직 검증되지 않았습니다.


API 문서는 기본적으로 비활성화됩니다. 개발 환경에서 `SWAGGER_ENABLED=true`와 `SWAGGER_API_DOCS_PATH=/api/docs`를 설정하면 문서를 활성화하고 경로를 지정합니다. 실제 Gateway 경유 문서 조회는 별도 확인이 필요합니다.

## GitHub Actions 배포

`dev`에 푸시하면 개발 Windows 러너에, `main`에 푸시하면 운영 EC2에 배포합니다. 각 브랜치에서 테스트를 통과한 실행 JAR를 이미지로 게시하고 해당 커밋 SHA 태그로 배포합니다. `develop` 푸시는 개발 이미지만 게시합니다.

GitHub 저장소의 **Settings → Environments**에서 `dev`와 `prod`에 각각 해당 환경의 값을 등록합니다. 이미지 게시와 배포 설정은 같은 이름의 Secret을 먼저 읽고, 비어 있으면 Variable을 읽습니다. 개발 DB 설정은 아래 우선순위를 따릅니다. 비밀번호, 토큰, SSH 개인키는 Secrets에 등록하는 것을 권장합니다.

배포는 DB 준비 확인 전까지 보류됩니다. 각 환경의 DB에서 현재 서비스에 필요한 테이블·컬럼·제약 조건과 진료과목 초기 데이터 및 기존 데이터 호환성을 확인한 뒤, GitHub **Settings → Environments**의 `dev`에는 `MATCHING_DEV_DB_SCHEMA_READY`, `prod`에는 `MATCHING_PROD_DB_SCHEMA_READY` 변수를 각각 `true`로 설정합니다. 설정하지 않거나 다른 값이면 자동·수동 배포가 컨테이너 교체 전에 실패합니다. 이 변수는 확인 사실을 기록할 뿐 DB를 직접 검사하지 않습니다. DB 연결 대상이나 스키마가 바뀌면 해당 변수를 지우고 다시 확인하세요. 운영 기존 데이터와 스키마 이관 검토는 [운영 DB 준비 검토](docs/ops/prod-matching-db-preparation.md)를 참고합니다.

CI는 배포 워크플로를 호출할 때 Secrets를 전달합니다. 이미지 게시와 배포 모두 `DOCKER_USERNAME`, `DOCKER_PASSWORD`로 Docker Hub에 로그인합니다. 배포 워크플로는 서비스 정의를 Compose의 표준 입력으로 전달합니다. Compose는 해당 실행의 환경변수를 컨테이너에 전달하고, 필수값이 비어 있으면 컨테이너를 교체하기 전에 배포를 중단합니다.

| 권장 등록 위치 | 이름 | 용도 |
| --- | --- | --- |
| Variables | `EUREKA_SERVER_URL` | 해당 환경의 Eureka 서버 주소. 컨테이너에서 접근 가능한 URL을 지정 |
| Variables | `MYSQL_URL` | 인증 정보가 없는 MySQL JDBC URL |
| Variables | `MYSQL_USERNAME` | 매칭 DB 사용자 |
| Secrets | `MYSQL_PASSWORD` | 매칭 DB 비밀번호 |
| Variables | `MATCHING_GATEWAY_BASE_URL` | 신뢰할 수 있는 Gateway 기본 주소. 운영은 HTTPS, 개발은 HTTP 허용 |
| Secrets | `MATCHING_AUTH_INTERNAL_TOKEN_SECRET` | Gateway와 공유하는 내부 토큰 서명 키. UTF-8 기준 32바이트 이상 |
| Secrets | `DOCKER_USERNAME`, `DOCKER_PASSWORD` | Docker Hub 계정과 이미지 게시·가져오기용 토큰 |
| Secrets (`prod`만) | `EC2_HOST`, `EC2_SSH_KEY`, `EC2_KNOWN_HOSTS` | 운영 호스트, SSH 개인키, 해당 호스트의 검증된 known_hosts 항목 |

개발 및 운영 배포에서는 DB 설정으로 `MYSQL_URL`, `MYSQL_USERNAME`을 Variables에, `MYSQL_PASSWORD`를 Secrets에 등록할 수 있습니다. 기존 `MATCHING_DB_*` 이름도 대체값으로 사용할 수 있으며 두 이름이 모두 있으면 `MYSQL_*`가 우선합니다. 운영 배포는 선택된 값을 컨테이너의 `MATCHING_DB_*`로 전달합니다.

선택 항목은 `IMAGE_REPOSITORY`(기본 `<DOCKER_USERNAME>/matching`), `IMAGE_TAG`(추가 게시 태그, 기본 `latest`), `SPRING_PROFILES_ACTIVE`(기본 `dev` 또는 `prod`), `COMPOSE_PROJECT_NAME`(기본 `matching-service`), `DOCKER_NETWORK`(기본 `louiekury-network`), 운영의 `EC2_USER`(기본 `ubuntu`)입니다. 수동 배포는 `IMAGE_TAG`를 지정하면 그 태그를, 생략하면 선택한 브랜치의 커밋 SHA를 사용합니다.

배포 대상 Docker 엔진에는 지정한 외부 네트워크가 있어야 합니다. 매칭 서비스는 그 네트워크에서 `matching-service:8080`으로 접근할 수 있습니다.

## 빌드와 검사

```bash
./gradlew test bootJar
```

기본 웹 테스트는 DB 연결을 사용하지 않습니다. 실제 MySQL 저장 검증은 별도로 실행해야 합니다.

## 매칭 요청 저장 정책

- 요청 UUID는 매칭 서비스가 생성합니다. 보호자별 멱등성 키는 요청과 같은 트랜잭션에서 고유하게 저장합니다. 같은 키와 다른 입력은 충돌입니다. 키는 요청과 함께 보관하며 별도 삭제 정책은 정하지 않았습니다.
- 위치 좌표는 소수점 이하 최대 6자리, 증상 메모는 최대 200자입니다. 요청 만료는 DB 시각 기준 60초, 최초 탐색 반경은 500m입니다. 지역은 비워 둘 수 있습니다.
- 매칭 전 담당 수의사와 병원은 비어 있습니다. 대기 중인 요청만 취소·수락할 수 있고, 기한이 지난 요청은 수락하지 않습니다. 상태 조회와 취소 요청 시 기한이 지난 대기 요청을 만료 처리합니다. 선택적으로 매칭 제안 스케줄러를 활성화할 수 있습니다.
- 상담 ID 연결과 이미지 접근 권한은 해당 서비스와의 계약이 필요합니다.

MySQL 통합 테스트는 별도로 준비한 테스트 DB를 사용합니다. 위 접속 환경 변수와 `MATCHING_DB_INTEGRATION=true`를 설정한 후 `./gradlew test --tests '*MatchingRequestIntegrationTest'`를 실행합니다. 테스트 전에 현재 서비스에 맞는 스키마와 진료과목 초기 데이터를 준비해야 합니다. 테스트는 검증 데이터를 생성합니다.

매칭 제안의 시간·거리 및 동시성 테스트는 **빈 전용 MySQL 인스턴스**에서만 실행합니다. `src/test/resources/matching-offer-isolated-mysql.sql`은 `matching_test`와 `svc_clinic`을 사용하는 테스트 전용 스키마이며, 먼저 빈 `matching_test` 데이터베이스를 만든 뒤 해당 SQL을 적용합니다. 스케줄러가 전체 대기 요청과 수의사 테이블을 조회·변경하므로 개발·운영 DB에서는 실행하지 않습니다. `MYSQL_URL`, `MYSQL_USERNAME`, `MYSQL_PASSWORD`를 격리 DB로 지정하고 아래 명령을 실행합니다.

```bash
MATCHING_SCHEDULER_ISOLATED_DB=true ./gradlew test --tests '*MatchingOfferSchedulerIntegrationTest'
```

## 진료 과목 검증

- 상담 기능은 매칭 서비스에 포함되며 진료 과목 목록은 매칭 DB의 `medical_subject`에서 관리합니다. 공통 ERD는 `svc_care.medical_subject`로 표기되어 있어 문서 동기화가 필요합니다.
- 상담 신청은 매칭 DB의 진료 과목 UUID 존재 여부를 검증합니다. 존재하지 않는 과목은 400으로 거절합니다. 실제 Gateway·Pet 연동은 검증되지 않았습니다.

## 상담 신청 API 구현 현황

- `POST /api/consultations`의 입력 검사와 저장 연결은 부분 구현 상태입니다. Bearer 형식의 `Authorization`과 `Idempotency-Key`가 필요합니다.
- Gateway가 전달한 `X-Account-Id`와 `X-Internal-Token`을 검증하고, Bearer 토큰의 보호자 식별자가 일치하는지 확인합니다. 이후 동일한 Bearer 토큰으로 Gateway의 `GET /pet-service/api/pets/{petId}`를 호출합니다. Bearer 토큰 자체의 유효성은 Gateway에서 확인해야 합니다.
- 인증과 반려동물 확인에는 환경 변수 `MATCHING_AUTH_INTERNAL_TOKEN_SECRET`과 `MATCHING_GATEWAY_BASE_URL`이 필요합니다. 비밀값은 Gateway 내부 토큰 서명 설정과 일치해야 하며 UTF-8 기준 32바이트 이상이어야 합니다. Gateway 주소는 신뢰할 수 있는 기본 주소로 설정합니다. 단일 `dev` 프로필에서는 HTTP를 허용하고 운영을 포함한 그 외 환경에서는 HTTPS를 사용합니다. 단일 `test` 프로필의 `127.0.0.1`은 HTTP를 허용합니다. 개발 환경에서 HTTP로 호출하면 사용자 Bearer 토큰이 암호화되지 않으므로 신뢰할 수 있는 격리된 네트워크에서만 사용해야 합니다.
- Gateway 매칭 라우트 활성화와 실제 Gateway·Pet 연동은 아직 검증되지 않았습니다. 인증, 반려동물 확인과 진료 과목 검증을 통과해야 신청을 저장합니다.
- 이미지 첨부는 아직 지원하지 않습니다. `mediaIds`는 생략하거나 `null`, 빈 배열로 보낼 수 있습니다.
- 검증을 통과해 저장되면 응답의 `requestId`는 매칭 요청의 UUID입니다. 실제 상담의 ID가 아니며, 상담 서비스와의 ID 연결은 아직 구현되지 않았습니다.

## 매칭 요청 상세 조회

- `GET /api/consultations/{requestId}`는 상담 신청 응답의 매칭 요청 UUID로 본인 요청을 조회합니다. Gateway 내부 인증과 Bearer 토큰이 필요합니다.
- 응답은 저장된 요청 ID, 반려동물·진료 과목 ID, 채널, 긴급 여부, 위치, 증상, 상태, 요청·만료 시각과 배정된 수의사·병원 ID를 포함합니다. 수의사·병원이 배정되지 않으면 ID는 `null`입니다.
- 저장된 상태가 `MATCHING`이고 DB 기준 만료 시각에 도달했다면 응답에 `EXPIRED`를 표시하며 조회 시 DB 상태를 변경하지 않습니다. 실제 상담 상세, 수의사·병원 이름, 상담일지와 첨부는 제공하지 않습니다.
- 반려동물 이름은 신청 시 저장한 `pet_name_snapshot`을 `petName`으로 반환합니다. 기존 이름이 없는 요청은 `petName: null`, `petNameAvailability: UNAVAILABLE`이며 이름이 있으면 `AVAILABLE`입니다. 조회로 기존 데이터를 바꾸지 않습니다.
- 잘못된 UUID는 400, 인증 실패는 401, 다른 보호자의 요청과 존재하지 않는 요청은 동일한 404로 처리합니다. 실제 Gateway·DB 연동 검증은 별도 확인이 필요합니다.
## 매칭 취소 API

`POST /api/consultations/{requestId}/cancellation`은 매칭 요청 UUID를 사용하며 요청 본문을 보내지 않습니다. Gateway 경로는 `/matching-service/api/consultations/{requestId}/cancellation`입니다. 신청 응답의 `requestId`는 상담 UUID가 아닙니다. 신청과 동일하게 Bearer 토큰과 Gateway 내부 인증 정보가 필요하며 요청한 보호자만 취소할 수 있습니다.

대기 중이고 DB 기준 기한이 지나지 않은 요청을 취소하면 `200`과 `{"data":{"requestId":"<UUID>","status":"CANCELLED"}}`를 반환합니다. 이미 취소된 요청의 재시도도 같은 결과를 반환합니다. 매칭 완료 또는 만료된 요청은 `409 STATE_CONFLICT`입니다. 기한에 도달한 대기 요청은 만료로 저장한 뒤 409를 반환합니다. 타인의 요청과 없는 요청은 `404`, 인증 실패는 `401`, 잘못된 UUID나 비어 있지 않은 본문은 `400`입니다.

매칭 완료 후 상담 취소와 취소 이벤트 발행은 구현 범위에 포함되지 않습니다. 실제 Gateway와 MySQL 연동 검증은 별도로 필요합니다.

## 진료과목 목록

`GET /api/medical-subjects`는 Gateway 내부 인증과 Bearer 토큰이 필요하며 `data` 배열에 `medicalSubjectId`(UUID)와 `name`을 반환합니다. 필요한 초기 데이터는 내과, 외과, 피부과, 안과, 치과, 기타이며 서비스가 자동으로 삽입하지 않습니다. 기존 UUID는 `MedicalSubjectIntegrationTest`에서 확인할 수 있습니다. 과목의 사용 중지 및 관리 기능은 아직 없습니다. 상담 신청 시 동일한 진료 과목 데이터의 UUID 존재 여부를 검증합니다. 실제 Gateway와 DB 연동은 별도 검증이 필요합니다.

기존 배포 DB는 현재 스키마 및 진료과목 UUID와의 호환성을 별도로 확인해야 합니다. 서비스는 기존 DB 구조나 데이터를 자동으로 이관하지 않습니다.

## 수의사 제안·수락 (선행 DB 적용 필요)

기능을 켜기 전에 실제 스키마와 사용자 권한을 확인하고 DB 담당자가 필요한 테이블을 준비해야 합니다. 자동 이관은 하지 않습니다. 아래 SQL은 공통 ERD의 컬럼을 기준으로 한 신규 설치용 예시이며, 기존 테이블이 있으면 차이를 확인한 뒤 적용 방식을 별도로 정해야 합니다. 실제 DB에 적용하거나 호환성을 검증하지 않았습니다. 매칭 DB 계정은 매칭 테이블 읽기·쓰기에 더해 같은 MySQL 인스턴스의 `svc_clinic.veterinarian`, `hospital`, `vet_duty_session`, `vet_hospital_affiliation` 읽기 권한이 필요합니다. 수락 시 `FOR SHARE` 잠금 읽기를 사용하므로 MySQL 8.0.22 이전 버전은 추가 잠금 권한이 필요하며 실제 버전과 권한을 확인해야 합니다. 서로 다른 인스턴스에 있다면 이 구현을 사용할 수 없습니다.

```sql
CREATE TABLE match_wave (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  uuid CHAR(36) NOT NULL UNIQUE,
  request_id BIGINT NOT NULL,
  wave_no INT NOT NULL,
  radius_m INT NOT NULL,
  started_at DATETIME(6) NOT NULL,
  finished_at DATETIME(6) NULL,
  UNIQUE KEY uk_wave_no (request_id, wave_no),
  CONSTRAINT fk_wave_request FOREIGN KEY (request_id) REFERENCES consultation_request(id)
) ENGINE=InnoDB;

CREATE TABLE match_offer (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  uuid CHAR(36) NOT NULL UNIQUE,
  request_id BIGINT NOT NULL,
  wave_id BIGINT NOT NULL,
  vet_uuid CHAR(36) NOT NULL,
  hospital_uuid CHAR(36) NOT NULL,
  distance_m INT NOT NULL,
  score DECIMAL(6,2) NOT NULL,
  status VARCHAR(20) NOT NULL,
  offered_at DATETIME(6) NOT NULL,
  respond_by DATETIME(6) NOT NULL,
  responded_at DATETIME(6) NULL,
  UNIQUE KEY uk_offer_vet (request_id, vet_uuid),
  KEY idx_offer_inbox (vet_uuid, status, offered_at),
  CONSTRAINT fk_offer_request FOREIGN KEY (request_id) REFERENCES consultation_request(id)
) ENGINE=InnoDB;

CREATE TABLE active_vet_assignment (
  vet_uuid CHAR(36) NOT NULL PRIMARY KEY,
  request_uuid CHAR(36) NOT NULL UNIQUE
) ENGINE=InnoDB;
```

`MATCHING_OFFER_SCHEDULER_ENABLED=true`로 실행하면 주기적으로 매칭 대기 요청에 대해 병원 좌표 기준 구면 거리를 계산하고 0초 500m, 10초 1km, 20초 1.5km, 30초 5km, 40초 10km 범위의 후보에게 제안을 생성합니다. 한 번 생성된 요청별 수의사 제안은 재생성하지 않습니다. 마감 시각은 기존 요청 생성 로직의 60초를 사용합니다. 요청별 현재 반경 내에서 병원 거리순으로 한 번에 한 수의사에게만 제안하고, 최대 5초 또는 전체 요청 만료 중 빠른 시각에 응답이 없으면 다음 후보에게 제안합니다. 거리가 같으면 수의사 UUID 순으로 정합니다. 스케줄러는 기본적으로 꺼져 있으며 설정·권한 오류가 발생하면 제안을 생성하지 않고 오류를 기록합니다. 주기 실행 방식이므로 단계 적용 시점은 부하나 장애에 따라 지연될 수 있습니다. GitHub 환경의 `MATCHING_OFFER_SCHEDULER_ENABLED` 변수를 `true`로 설정해 배포 컨테이너에 전달할 수 있습니다.

Gateway 인증 계정 UUID를 `svc_clinic.veterinarian.account_uuid`와 대조합니다. `GET /api/veterinarians/me/matching-offers`는 유효한 본인 제안 목록을 반환하며, `POST /api/veterinarians/me/matching-offers/{offerId}/acceptance`는 본인 제안을 수락합니다. `is_available = 1`, 종료되지 않은 근무·병원 소속과 요청 채널 허용을 확인합니다. `veterinarian.status` 값의 의미와 실제 계정 매핑은 아직 확인되지 않았습니다. 예약 테이블의 수의사 UUID 유일 키로 이 서비스에서 동시 중복 배정을 방지하며 수락·배정·다른 제안 상태 변경은 같은 트랜잭션에서 수행합니다. 실제 Gateway 경로와 수의사 로그인을 검증하지 않았습니다.

수의사가 다른 요청에 이미 배정되면 해당 수의사의 남은 제안은 목록에서 제외합니다. 스케줄러는 다음 실행 때 해당 제안을 `SUPERSEDED`로 처리하고 기존 응답 기한이 남았어도 다음 후보를 탐색합니다.

채팅 상담 종료가 성공하면 해당 상담의 수의사와 요청이 모두 일치하는 `active_vet_assignment`를 삭제합니다. 화상 종료는 아직 지원하지 않으며 해당 배정을 유지합니다. 다른 서비스가 이 테이블을 거치지 않고 별도 상담을 만들면 중복을 막을 수 없습니다. 격리 MySQL 8.4의 테스트 스키마에서 반경·시간 경계, 순차 제안, 수락 간 및 수락·취소 경합을 검증했습니다. 배포 DB 스키마·외부 서비스 연동, 부하 및 장애 복구는 검증되지 않았습니다.

## 내 매칭 요청 목록 API

`GET /api/consultations`는 인증된 보호자의 매칭 요청만 반환합니다. `petId`, `status`, `page`(0부터, 기본 0), `size`(1~100, 기본 20)를 선택할 수 있습니다. 조회 결과는 요청 시각과 UUID의 내림차순입니다. 만료 시각이 지난 대기 요청은 조회 응답과 필터에서 `EXPIRED`로 취급하며 DB 상태는 변경하지 않습니다.

응답의 `scope`는 `MATCHING_REQUESTS_ONLY`입니다. 신규 신청 시 Pet 서비스가 확인한 이름을 저장해 목록에 표시하며, 기존 이름이 없는 요청은 `petNameAvailability: UNAVAILABLE`로 표시합니다. 상담 이력·상담 ID와 수의사 이름은 제공하지 않습니다. 상담 및 이름 제공 계약과 삭제·보존 정책이 아직 확정되지 않아 전체 상담 목록이 아닙니다. offset 페이지 조회 사이에 새 요청이 생기면 항목이 중복되거나 누락될 수 있습니다. 실제 Gateway·DB 연동 검증 여부는 별도 확인해야 합니다.

신규 신청의 반려동물 이름 저장과 목록 조회에 앞서 매칭 DB에 `ALTER TABLE consultation_request ADD COLUMN pet_name_snapshot VARCHAR(50) NULL;`을 운영 절차에 따라 적용해야 합니다. 이 서비스는 스키마를 자동 이관하지 않습니다. 기존 행은 NULL로 유지되며 멱등 재시도도 기존 스냅샷을 덮어쓰지 않습니다. Pet의 응답 본문·식별자·이름이 유효하지 않거나 응답이 지연되면 신청을 저장하지 않고 503을 반환합니다. 이름 보관 기간과 삭제 전파 정책은 별도 확정이 필요합니다.

## 매칭된 수의사 정보 조회

`GET /api/consultations/{requestId}/veterinarian`은 인증된 보호자의 매칭 요청 UUID를 사용합니다. Gateway 경로는 `/matching-service/api/consultations/{requestId}/veterinarian`이며 Bearer 토큰과 Gateway 내부 인증이 필요합니다. `MATCHED` 요청에 저장된 수의사와 병원 UUID로 같은 MySQL 인스턴스의 `svc_clinic.veterinarian`과 `svc_clinic.hospital`에서 현재 이름을 조회합니다. 배정 당시 병원 UUID를 사용하며 이름의 과거 스냅샷은 저장하지 않습니다. 매칭 DB 계정에는 두 테이블에 대한 읽기 권한이 필요합니다.

성공 시 `data`에 `veterinarianId`, `name`, `hospital`의 `hospitalId`와 `name`을 반환합니다. 잘못된 UUID는 400, 인증 실패는 401, 다른 보호자의 요청과 없는 요청은 404, 매칭이 확정되지 않은 요청은 409입니다. 배정 ID 누락은 500이며 수의사·병원 정보가 없거나 clinic DB 조회가 실패하면 503입니다. 실제 clinic DB 스키마·접근 권한과 Gateway 연동은 별도 확인해야 합니다. 상담 연결에 사용되는 배정 정보와 실제 상담 상대의 일치는 실제 연동에서 검증되지 않았습니다.

## 상담 연결 API

`POST /api/consultations/{requestId}/connections`는 매칭 요청 UUID를 사용합니다. Bearer 인증과 Gateway 내부 인증 정보, 1~128자의 공백 없는 출력 가능 ASCII `Idempotency-Key`가 필요합니다. 신청한 보호자 또는 해당 요청에 배정된 수의사만 호출할 수 있고, `MATCHED` 요청의 선택 채널에 따라 상담과 화상 세션 또는 채팅방을 생성하거나 재사용합니다. 다른 사용자와 없는 요청은 404, 매칭 상태·기존 상담 정보 충돌은 409, 저장소나 설정이 유효하지 않은 경우 등은 503입니다. 같은 계정의 같은 키를 다른 요청에 재사용하면 충돌하며 키는 별도 삭제 정책 없이 저장됩니다.

응답 `data`에는 `consultationId`, `channel`, `status`, `serverUrl`, `participantToken`이 있습니다. `VIDEO`의 상태는 `READY`이며 `CHAT`의 상태는 `PREPARED`이고 서버 주소와 토큰은 `null`입니다. `VIDEO`의 토큰은 해당 방과 참가자로 제한되며 유효기간은 5분입니다. 응답은 `Cache-Control: no-store`이며 토큰을 로그에 기록하거나 타인에게 전달하지 마세요. 재시도 시 상담과 방은 재사용하지만 토큰 값은 달라질 수 있습니다. 동일한 LiveKit 프로젝트에서 진행 중인 상담의 미종료 `LIVE` 화상방도 재사용합니다. 방을 조회한 이후 응답을 전달하기 전 종료되는 경합과 실제 LiveKit 방의 존재 여부는 별도 확인이 필요합니다. `READY`와 `PREPARED`는 각각 화상 접속 정보 또는 채팅방 메타데이터가 준비됐다는 뜻이고 실제 두 참가자의 연결이나 상담 진행을 뜻하지 않습니다. 채팅 연결 준비 시 MongoDB 읽기를 확인하지만 쓰기 권한과 트랜잭션 성공을 보장하지는 않습니다.

채팅 연결은 MongoDB 준비 확인 뒤 상담 참여 권한과 방 상태를 다시 확인합니다. 그 전에 방이 종료됐다면 409를 반환합니다. 재확인 직후부터 응답 전달 전까지 종료되는 경합은 남아 있어 응답만으로 방이 계속 열려 있다고 보장하지 않습니다.

LiveKit Cloud 사용을 위해 각 환경에 `LIVEKIT_URL`(사용자 정보·쿼리·프래그먼트가 없는 `wss` 주소), `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`(UTF-8 기준 32바이트 이상)을 설정합니다. GitHub 배포 환경에서는 URL을 Variables에, 키와 시크릿을 Secrets에 등록합니다. 배포 워크플로는 값이 비어 있어도 기존 배포를 중단하지 않지만, 화상 연결 API는 설정이 없거나 유효하지 않으면 503을 반환합니다. 실제 LiveKit 계정이나 비밀값은 저장소에 기록하지 않습니다.

실행 전 매칭 DB와 같은 MySQL 인스턴스의 `svc_care`, `svc_clinic` 스키마 접근 권한을 준비하고 신청 진료과 UUID와 `svc_care.medical_subject.uuid`가 일치하는지 확인해야 합니다. 매칭 DB 계정은 매칭 요청·멱등성 테이블 및 `svc_care.consultation`, `svc_care.video_session`, `svc_care.chat_room`의 조회·쓰기와 `svc_care.medical_subject`, `svc_clinic.veterinarian` 조회 권한이 필요합니다. [수동 DB 준비 SQL](src/main/resources/sql/connection-schema.sql)의 중복 조회 결과가 비어 있는지 확인하고 기존 데이터와 적용·롤백 방안을 검토한 뒤 이 SQL을 적용합니다. 이 SQL은 멱등성 테이블과 상담 요청별·화상 상담별 유일 제약을 추가하며 서비스가 자동으로 적용하지 않습니다. 기존 다중 세션이나 중복 상담이 있다면 임의로 삭제하지 말고 먼저 정리 방안을 결정해야 합니다.

## 상담 텍스트 메시지 API

`POST /api/consultations/{requestId}/messages`에 `{"text":"내용"}`과 `Idempotency-Key`를 보내면 저장합니다. 내용은 공백만으로 이루어질 수 없고 최대 4,000자입니다. 같은 방·보낸 사람·키의 같은 내용 재시도는 기존 메시지를 반환하며 다른 내용은 409입니다. 본인이나 배정된 수의사이며 채팅방이 준비된 요청만 사용할 수 있습니다.

`GET /api/consultations/{requestId}/messages?after=0`은 `sequence` 오름차순으로 최대 100건을 반환합니다. `after` 기본값은 0이며 마지막으로 받은 `sequence`를 다음 `after`로 사용해 계속 조회하거나 폴링합니다. 각 메시지는 `id`, `sequence`, `senderId`, `text`, `createdAt`을 포함합니다. 두 API는 Bearer 및 Gateway 내부 인증이 필요하며 응답에 `Cache-Control: no-store`를 적용합니다.

종료된 채팅방에서도 해당 상담의 보호자와 배정된 수의사는 저장된 메시지를 조회할 수 있습니다. 새 메시지 전송은 준비 상태의 방에서만 허용하며 종료된 방과 권한이 없는 요청은 404를 반환합니다.

채팅 사용 전 `CHAT_MONGODB_URI`와 `CHAT_MONGODB_DATABASE`를 지정합니다. GitHub 배포 환경에서는 URI를 Secrets에, DB 이름을 Variables에 등록합니다. 메시지 순번과 저장을 트랜잭션으로 처리하므로 트랜잭션을 지원하는 MongoDB replica set이 필요합니다. `chat_messages`와 `chat_message_counters`에 대한 권한을 준비하고, [MongoDB 인덱스 스크립트](src/main/resources/sql/chat-mongodb-index.js)를 전용 채팅 DB에 수동 적용합니다. 기존 메시지가 있으면 순번 누락과 중복을 조사하고 별도 이관 계획을 먼저 세워야 합니다. 서비스는 인덱스를 자동으로 적용하지 않습니다. MongoDB 연결은 TLS와 서버 호스트명 검증을 강제하며 서버 선택 시간은 3초, 작업 시간은 5초로 제한합니다. 격리 테스트에서만 단일 `test` 프로필과 `127.0.0.1` 단일 호스트, `directConnection=true`, `tls=false`를 모두 지정하면 평문 연결을 허용합니다. 상담·방 생성의 MySQL 트랜잭션은 MongoDB 준비 확인 전에 종료되며 이후 확인에 실패해도 생성된 상담·방은 재시도 시 재사용합니다. 설정·연결·저장 장애는 503으로 처리합니다.

텍스트 메시지는 폴링 방식이며 이미지 첨부, 화상 실제 연결 여부 확인·종료 및 프론트 화면은 아직 구현되지 않았습니다.

## 상담 종료 요청 API

`POST /api/consultations/{consultationId}/termination`은 실제 상담 UUID, Bearer 및 Gateway 내부 인증과 `Idempotency-Key`를 사용하고 본문은 받지 않습니다. 보호자 또는 배정 수의사의 채팅 종료를 처리한 뒤 접수 결과를 202로 반환하며, `GET /api/consultations/{consultationId}/termination-actions/{actionId}`로 결과를 확인합니다. 현재 채팅 종료는 동기 처리이고 화상 종료 요청은 503을 반환합니다. 상담 업무 완료나 일지·정산 처리는 포함하지 않습니다.

종료 API를 사용하기 전 [수동 스키마](src/main/resources/sql/termination-schema.sql)의 소유권·기존 데이터 호환성·접근 권한과 적용·롤백 방법을 확인해야 합니다. 서비스는 스키마를 자동 적용하지 않습니다. 실제 Gateway·배포 DB·LiveKit 연동은 검증하지 않았습니다.

## 상담 연결 검증

격리된 MySQL 8.4.13에서 수동 SQL 적용 후 12개 동시 요청의 상담·방 중복 방지, 타인 접근과 멱등 키 충돌을 확인했습니다. 격리 MongoDB 8.0 replica set에서는 105건 메시지의 커서 조회, 재전송·내용 충돌과 30건 동시 전송 순번을 확인했습니다. 응답하지 않는 TLS 서버에 대한 시간 제한도 별도 테스트했습니다. 이는 전용 테스트 스키마의 결과이며 실제 배포 DB, Gateway, LiveKit 및 두 참가자의 실제 연결 검증을 대신하지 않습니다.

DB 통합 검사는 데이터를 생성하므로 **빈 전용 테스트 인스턴스에서만** 실행합니다. MySQL은 테스트가 사용하는 `consultation_request`, `connection_idempotency`, `svc_care`, `svc_clinic` 스키마와 수동 SQL을 미리 준비해야 합니다. 전용 테스트 계정 설정은 테스트 코드를 확인합니다. MongoDB는 트랜잭션을 지원하는 replica set과 `isolated_connection_test` DB가 필요합니다. 아래 환경 변수는 각각 준비한 격리 인스턴스의 주소로 지정합니다. MongoDB 평문 연결 예외는 앞의 로컬 테스트 조건에 한정됩니다.

```bash
I40_ISOLATED_MYSQL_URL='<전용 MySQL JDBC URL>' ./gradlew test --tests '*IsolatedMysqlConnectionIntegrationTest'
I40_ISOLATED_MONGO_URI='<전용 MongoDB URI>' ./gradlew test --tests '*IsolatedMongoConnectionIntegrationTest'
./gradlew test --tests '*MongoUnresponsiveServerTest'
```

## 매칭 상태 실시간 구독

`GET /api/consultations/{requestId}/stream`은 신청의 매칭 요청 UUID로 본인 상태를 구독합니다. Gateway 경로는 `/matching-service/api/consultations/{requestId}/stream`입니다. `Authorization: Bearer <토큰>`과 Gateway 내부 인증이 필요합니다. Bearer 헤더를 보낼 수 있는 스트림 클라이언트를 사용하고 토큰을 URL에 넣지 않습니다. 잘못된 UUID는 400, 인증 실패는 401, 다른 보호자의 요청과 없는 요청은 같은 404, 연결 한도 초과는 503입니다. 스트림 연결 전에 발생한 오류는 `application/json` 공통 오류 응답으로 반환하며 예상하지 못한 서버 오류는 500입니다.

응답은 JSON 래퍼가 없는 `text/event-stream`이며, `status` 이벤트의 `data`에 `requestId`, `status`, `requestedAt`, `expiresAt`, `elapsedSeconds`, `veterinarianId`, `hospitalId`를 보냅니다. 연결 직후 현재 상태를 전송하고, 대기 중에는 DB의 현재 상태를 약 1초 간격으로 조회해 바뀌면 전송합니다. `MATCHED`, `CANCELLED`, `EXPIRED`를 전송한 뒤 연결을 종료합니다. 만료 시각이 지난 `MATCHING`은 DB 상태를 변경하지 않고 `EXPIRED`로 표시합니다. 구독 하나당 조회마다 단일 SELECT를 실행하며, 조회 주기와 DB 부하에 따라 전달이 지연될 수 있습니다.

연결은 인스턴스당 최대 32개이며 최대 60초 또는 Bearer·내부 토큰 만료 중 빠른 시각까지 유지합니다. 상태 변화가 없으면 약 15초마다 heartbeat 주석을 보냅니다. 연결이 끊기거나 만료되면 인증을 갱신하고 상태 조회 API로 최신 상태를 확인한 뒤 다시 연결합니다. 이벤트 이력 및 `Last-Event-ID` 재생은 지원하지 않으므로 끊긴 동안의 모든 변경이 전달된다고 보장하지 않습니다. DB나 연결 오류도 스트림 종료로 나타날 수 있습니다.

이 API는 매칭 요청 상태만 제공하며 상담 연결·진행·종료는 포함하지 않습니다. 실제 Gateway의 스트리밍·시간 제한, 실제 DB와 배포 환경의 연결 수·부하·다중 인스턴스 동작은 별도 검증이 필요합니다.
