# matching-service

매칭 서비스의 기본 Spring Boot 프로젝트입니다.

## 실행

Java 17과 MySQL이 필요합니다. 데이터베이스를 미리 만든 뒤 다음 환경 변수를 설정합니다.

- `MATCHING_DB_URL`: MySQL JDBC 접속 주소
- `MATCHING_DB_USERNAME`: DB 사용자 이름
- `MATCHING_DB_PASSWORD`: DB 비밀번호

```bash
./gradlew bootRun
```

기본 포트는 8080입니다. 스키마는 Liquibase 변경 이력으로 관리하며, Hibernate의 자동 스키마 변경은 사용하지 않습니다. 현재 변경 이력은 비어 있으며 매칭 요청 테이블은 아직 생성하지 않습니다.

## 빌드와 검사

```bash
./gradlew test bootJar
```

기본 웹 테스트는 DB 연결을 사용하지 않습니다. 실제 MySQL 저장 검증은 별도로 실행해야 합니다.
