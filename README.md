# reservation-template — 한정판매 주문/결제 트랜잭션 경계 POC

하나의 큰 `@Transactional` 흐름에서 시작해, 커밋 단위로 외부 호출(PG/WMS)을 DB 트랜잭션 밖으로 밀어내고 실패·timeout·중복·재시도를 상태와 조건부 update 로 방어하는 과정을 학습용으로 남긴 POC.

## 스택
- Spring Boot 4.1.0 / Kotlin 2.3.21 / Java 25 / Gradle 9.5.1
- 영속성: JPA(쓰기) + jOOQ(조회·조건부 update) 하이브리드
- DB: MySQL 8.0 (로컬 docker-compose, 테스트 Testcontainers)
- 스키마 단일 소스: Flyway. jOOQ 는 그 SQL 을 DDL 로 파싱해 코드 생성(DB 불필요, POJO OFF)
- MSA 가정: PG·WMS 는 in-process mock

## 모듈
```
apps/order-api          주문/결제 API (이후 Redis 선점·PG·확정 tx)
apps/shipment-worker    출고 워커 (Commit 5에서 추가)
modules/jpa             DataSource·Flyway·jOOQ codegen·BaseEntity (공유)
modules/redis           Redis 재고 선점 (Commit 3에서 추가)
```

## 로컬 실행
```bash
docker compose -f docker/compose.yml up -d
./gradlew :apps:order-api:bootRun
```

## 빌드/테스트
```bash
./gradlew build          # jOOQ codegen 포함 전체 빌드
./gradlew :apps:order-api:test
```

## 모듈 (최종)
```
apps/order-api          주문/결제 API (Redis 선점 · PG 승인 · 짧은 확정 tx)
apps/shipment-worker    출고 워커 (@Scheduled, jOOQ 조건부 claim, WMS mock)
modules/jpa             DataSource · Flyway · jOOQ codegen · BaseEntity (공유)
modules/redis           Redis 재고 선점 인프라
```

## 실행
```bash
docker compose -f docker/compose.yml up -d        # mysql + redis
./gradlew :apps:order-api:bootRun                 # 주문 API
./gradlew :apps:shipment-worker:bootRun           # 출고 워커 (별도 터미널)
```

## 문서
- 커밋별 트랜잭션 경계 변화: [docs/transaction-evolution.md](docs/transaction-evolution.md)
- 실패 시나리오 · 최종 시퀀스 다이어그램 · 장단점: [docs/failure-scenarios.md](docs/failure-scenarios.md)
