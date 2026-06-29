# 트랜잭션 경계 진화 기록

한정판매 주문/결제 흐름을, 하나의 큰 트랜잭션에서 시작해 커밋 단위로 외부 호출을 트랜잭션 밖으로 밀어내며 진화시킨 기록이다. 각 커밋은 하나의 판단만 담는다.

- 빌드 스택: Spring Boot 4.1.0 / Kotlin 2.3.21 / Java 25 / Gradle 9.5.1
- 영속성: JPA(쓰기) + jOOQ(조회·조건부 update) 하이브리드. jOOQ codegen 은 Flyway SQL 을 단일 스키마 소스로 삼아 DB 없이 생성(POJO OFF).
- DB: MySQL 8.0 (로컬 docker-compose, 테스트 Testcontainers)
- MSA 가정: PG·WMS 는 별도 인스턴스 없이 in-process mock. connection timeout 은 결제 포함 최대 1분.

---

## Commit 0. 멀티모듈/인프라 스캐폴드

### 이 커밋의 목적
주문/결제 흐름을 올리기 전, 멀티모듈 + 하이브리드 영속성(JPA 쓰기 / jOOQ 조회) + Flyway(스키마 단일 소스) + jOOQ codegen + MySQL(Testcontainers) 파이프라인이 끝까지 동작하는 토대를 만든다.

### 이전 구조의 문제
단일 모듈 Spring Initializr 골격뿐. 트랜잭션 경계를 실험할 도메인도, jOOQ 도, 모듈 분리도 없다.

### 이번 커밋에서 바꾼 점
- 단일 모듈 → 멀티모듈(`apps:order-api`, `modules:jpa`). `apps/*` 만 BootJar.
- `modules:jpa`: `BaseEntity`, Flyway, jOOQ codegen(DDLDatabase, POJO OFF), `spring-boot-starter-data-jpa` + `spring-boot-starter-jooq` 공유.
- `example` 수직 슬라이스로 하이브리드 증명: `ExampleRepositoryImpl` 이 쓰기는 `JpaRepository`, 조회는 `DSLContext`.
- 공통 `ApiResponse` / `CoreException` / `ErrorType` / `ApiControllerAdvice`.
- `docker/compose.yml`(mysql:8.0), Testcontainers 통합테스트.

### 트랜잭션 경계 (안 / 밖)
아직 단일 도메인 CRUD 수준. `ExampleService.create` 에만 `@Transactional`. 외부 호출 없음.

### 해결된 리스크
- jOOQ codegen 이 최신 스택(Boot 4.1 / Java 25 / Gradle 9.5)에서 동작함을 확인.
- 스키마 단일 소스(Flyway) ↔ JPA `validate` ↔ jOOQ 생성 코드의 정합성 확보.

### 새로 생긴 리스크
- 두 앱이 같은 DB 를 공유하게 될 예정(워커 추가 시). Flyway 실행 주체를 order-api 로 한정해야 한다.

### 아직 해결하지 않은 것
- 주문/결제/재고/출고 도메인 전부. 외부 호출(PG/WMS), Redis 선점, 워커.

### 다음 커밋 후보
- Commit 1: 가장 단순한 주문/결제 흐름(의도적으로 하나의 `@Transactional`).

---

## Commit 1. 가장 단순한 주문/결제 흐름

### 이 커밋의 목적
주문 요청 → 재고 확인 → PG 결제 승인 → 주문/결제 저장을, 일부러 가장 단순하게 **하나의 `@Transactional`** 안에서 처리한다. 트레이드오프를 눈으로 보기 위한 출발점.

### 이전 구조의 문제
주문 도메인 자체가 없었다.

### 이번 커밋에서 바꾼 점
- Flyway V2: `product`(시드 1행), `orders`, `payment`.
- `OrderService.placeOrder` 하나에 흐름 전체. 조회(재고/가격)는 jOOQ, 저장(주문/결제)은 JPA.
- `PaymentGateway` 포트 + `PaymentGatewayMock`(RTT 800ms 모사). MSA 외부 PG 를 in-process mock 으로.
- `POST /api/v1/orders`.

### 트랜잭션 경계 (안 / 밖)
트랜잭션 안 (전부):
- 재고/가격 조회
- **PG 승인 호출 (★ 외부 호출이 트랜잭션 안)**
- 주문 저장
- 결제 저장

트랜잭션 밖:
- 없음

### 해결된 리스크
- 없음(의도적으로 단순화). 성공 경로만 동작.

### 새로 생긴 리스크
- **PG RTT 동안 DB 커넥션 점유**: `approve` 가 트랜잭션 안에 있어, RTT(여기선 800ms, 실제로는 수 초~timeout)만큼 커넥션을 잡고 있는다. 풀이 작으면(현재 max 5) 동시 주문이 몰릴 때 커넥션 풀 고갈.
- **외부 timeout 이 트랜잭션 시간을 직접 늘린다** → 락 점유 시간 증가, 장애 전파.
- 재고를 확인만 하고 **차감/선점하지 않음** → 동시성 하 oversell 가능.
- 중복 주문 요청 방어는 DB unique(`order_id`)뿐 → 중복 시 예외만 발생(멱등 처리 아님).

### 아직 해결하지 않은 것
- PG 승인을 트랜잭션 밖으로 빼기, 보상(취소), Redis 선점, 출고/워커.

### 다음 커밋 후보
- Commit 2: PG 승인을 DB 트랜잭션 밖으로 분리(Facade + OrderConfirmTxService), 저장 실패 시 PG 취소 보상.

---

## Commit 2. PG 승인을 DB 트랜잭션 밖으로 분리

### 이 커밋의 목적
외부 호출(PG 승인)을 DB 트랜잭션 밖으로 빼서, 트랜잭션이 PG RTT 동안 커넥션을 점유하지 않게 한다.

### 이전 구조의 문제
Commit 1 은 PG 승인이 `@Transactional` 안에 있어 RTT 만큼 DB 커넥션을 점유했다.

### 이번 커밋에서 바꾼 점
- `OrderFacade`(**@Transactional 없음**)가 흐름을 조율: 조회 → PG 승인 → 확정 tx 호출 → 실패 시 보상.
- `OrderConfirmTxService`(@Transactional)는 순수 DB write 만: 주문 / 결제 / 재고 확정 이력 저장.
- `PaymentGateway.cancel` 추가. Flyway V3: `stock_confirm_history`, `compensation_log`.
- 컨트롤러 → OrderService 단일 tx → **컨트롤러 → Facade(무tx) → ConfirmTxService(tx)** 로 리팩터.

### 트랜잭션 경계 (안 / 밖)
트랜잭션 안:
- 주문 저장
- 결제 승인 정보 저장
- 재고 확정 이력 저장

트랜잭션 밖:
- PG 승인 요청
- PG 취소 요청(보상)
- 재고/가격 조회

### 해결된 리스크
- PG RTT 가 더 이상 DB 커넥션/트랜잭션을 점유하지 않는다. 트랜잭션은 순수 DB write 만이라 짧다.

### 새로 생긴 리스크
- **PG 승인 성공 후 DB 저장 실패** 구간이 생긴다(부분 실패). → Facade 가 PG 취소로 보상.
- **보상(PG 취소)마저 실패**할 수 있다. → `compensation_log`(PENDING)로 재처리 대상 기록. 운영/배치가 이후 재시도해야 한다.
- 보상은 best-effort 다. 취소 실패 후 기록까지 실패하면(이중 실패) 유실 가능 → 실서비스라면 트랜잭셔널 아웃박스/모니터링 필요.

### 아직 해결하지 않은 것
- 재고의 원자적 선점/차감(아직 확인만). 중복 주문 멱등 처리. WMS/출고.

### 다음 커밋 후보
- Commit 3: Redis 재고 선점(DB 트랜잭션 밖, 원자적), 멱등 처리, 결제 실패 시 선점 복구.
