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

---

## Commit 3. Redis 재고 선점

### 이 커밋의 목적
DB 트랜잭션 전에, 재고를 Redis 에서 **원자적으로 선점**한다. 동시성 하 oversell 과 중복 주문을 막는다.

### 이전 구조의 문제
재고를 확인만 하고 차감/선점하지 않아 동시 주문 시 oversell 가능했다. 중복 주문 방어도 DB unique 예외뿐이었다.

### 이번 커밋에서 바꾼 점
- `modules:redis` 추가. `StockReservationService` 포트 + `StockReservationRedisRepository`(Lua).
- Lua 원자 연산: `reserve_stock.lua`(재고 확인+차감), `release_stock.lua`(복구). 둘 다 원자/멱등.
- 키 분리: `stock:{productId}`(재고 카운터), `reservation:{orderId}`(선점 마킹 + TTL 300s).
- Facade 흐름: **Redis 선점(tx 밖) → PG 승인(tx 밖) → 확정 tx**. 단계별 실패 시 선점 복구.
- 멱등: 같은 orderId 재요청 시 `ALREADY_RESERVED` → 완료 주문이면 기존 결과 반환(PG 재승인 없음), in-flight 면 CONFLICT.

### 트랜잭션 경계 (안 / 밖)
트랜잭션 안:
- 주문 / 결제 / 재고 확정 이력 저장(변동 없음)

트랜잭션 밖:
- **Redis 재고 선점/복구** (원자 연산, DB 트랜잭션과 무관)
- PG 승인 / 취소

### 해결된 리스크
- 동시성 하 oversell → Lua 원자 연산으로 차단(Redis 단일 스레드 + 스크립트 원자성).
- 중복 주문 → `reservation:{orderId}` 멱등 키로 중복 차감 방지 + 완료 주문 결과 재반환.
- 결제 실패/이탈 → 선점 복구(release) 또는 TTL 만료로 재고 자동 회수.
- 서버 장애로 release 누락 → TTL 만료가 안전망.

### 새로 생긴 리스크
- **Redis 와 DB 재고의 정합**: Redis 가 재고 권위가 되고 DB `product.stock` 은 초기 warm-up 값으로만 쓰인다. Redis 유실/리셋 시 재초기화 정책 필요(POC 범위 밖).
- **Redis 선점 성공 후 서버 즉시 장애** → DB 미반영. TTL 로 회수되지만, 그 사이 재고가 과소 노출될 수 있음(보수적). 운영에선 모니터링 대상.
- TTL 길이 트레이드오프: 짧으면 정상 결제 중 만료 위험, 길면 이탈 재고 회수 지연.
- 멱등 in-flight 판정이 단순(주문 row 유무) → 동시 동일 orderId 경합은 CONFLICT 로만 처리.

### 아직 해결하지 않은 것
- 확정 트랜잭션에 출고 요청 이력 포함(이벤트 유실 방지). WMS 출고/워커.

### 다음 커밋 후보
- Commit 4: 확정 트랜잭션 최소화 + 출고 요청 이력(PENDING)을 같은 트랜잭션에 저장.

---

## Commit 4. DB 확정 트랜잭션 최소화 + 출고 요청 이력

### 이 커밋의 목적
확정 트랜잭션을 외부 RTT 0의 순수 DB write 로 유지하면서, "출고를 보내야 한다"는 사실을 같은 트랜잭션에 남겨 결제 완료 후 출고 이벤트 유실을 막는다.

### 이전 구조의 문제
결제는 완료됐는데 출고를 보내야 한다는 사실이 어디에도 영속화되지 않았다. 결제 직후 서버가 죽으면 출고가 누락된다.

### 이번 커밋에서 바꾼 점
- Flyway V4: `shipment_request`(order_id, product_id, quantity, status).
- `OrderConfirmTxService.confirm` 이 출고 요청 이력을 **PENDING 으로 같은 트랜잭션에 저장**.
- `ShipmentRequest` 엔티티 + 상태 enum(PENDING/SENDING/SENT/UNKNOWN/FAILED_RETRYABLE) 정의(전이는 Commit 5).

### 트랜잭션 경계 (안 / 밖)
트랜잭션 안 (전부 순수 DB write, 외부 RTT 0):
- 주문 상태 PAYMENT_COMPLETED
- 결제 승인 정보
- 재고 확정 이력
- **출고 요청 이력 PENDING**

트랜잭션 밖:
- WMS 호출 자체 (Commit 5 워커)
- Redis 선점/복구, PG 승인/취소

### 해결된 리스크
- **출고 이벤트 유실 방지**: 결제 완료와 "출고 보내야 함(PENDING)"이 원자적으로 함께 커밋된다. 결제 직후 서버가 죽어도 PENDING 행이 남아 워커가 집어간다.
- 확정 트랜잭션은 여전히 짧다(외부 호출 없음).

### 새로 생긴 리스크
- PENDING 행이 쌓이기만 하고 아직 아무도 WMS 로 보내지 않는다(전송 주체 부재) → Commit 5 워커 필요.
- "미전송 출고 요청 이력"은 사실상 아웃박스 패턴이지만, 폴링/정리 주체가 없으면 적체된다.

### 아직 해결하지 않은 것
- WMS 전송, 다중 워커 동시 claim, timeout=미확정(UNKNOWN) 처리.

### 다음 커밋 후보
- Commit 5: 별도 워커가 PENDING 을 조건부 claim → WMS 전송 → 상태 반영. timeout 은 UNKNOWN.

---

## Commit 5. WMS 출고 지시를 워커로 분리

### 이 커밋의 목적
결제 응답 경로에서 WMS 호출을 완전히 제거하고, 별도 워커가 PENDING 출고 요청을 집어 WMS 로 보낸다.

### 이전 구조의 문제
PENDING 출고 요청은 쌓이지만 아무도 WMS 로 보내지 않았다(전송 주체 부재).

### 이번 커밋에서 바꾼 점
- `apps:shipment-worker` 별도 앱(별도 프로세스). modules:jpa(jOOQ) 공유, flyway 는 order-api 가 소유(워커는 비활성).
- `@Scheduled` 폴러: PENDING 조회 → **PENDING→SENDING 조건부 update claim** → WMS 전송 → 상태 반영.
- `WmsClient` + `WmsClientMock`(RTT). Flyway V5: `wms_shipment_id`, `attempt_count`, `last_attempt_at` 추가.
- 상태: PENDING / SENDING / SENT / UNKNOWN / FAILED_RETRYABLE.

### 트랜잭션 경계 (안 / 밖)
- 결제 응답 경로(order-api): WMS 호출 **없음**. 출고 요청은 PENDING 으로만 남긴다.
- 워커: 각 상태 전이는 단건 조건부 update(짧은 자동커밋). WMS 호출은 트랜잭션 밖.

### 해결된 리스크
- **결제 응답 경로에서 WMS RTT 제거**: 결제 응답이 WMS 지연/장애에 영향받지 않는다.
- **워커 중복 실행 안전**: PENDING→SENDING 을 `update ... where status='PENDING'` 으로 claim → 동시에 N개 워커가 잡아도 1개만 1행을 바꾼다(테스트로 검증).
- **WMS timeout = 미확정(UNKNOWN)**: 실패로 단정하지 않는다. 출고가 됐는지 모르므로 UNKNOWN 으로 남겨 재조회/운영 재처리 대상으로 둔다(중복 출고 방지).

### 새로 생긴 리스크
- **UNKNOWN 의 해소 주체 부재**: UNKNOWN 은 자동으로 풀리지 않는다. WMS 조회 API 또는 운영 재처리 루프가 필요(POC 범위 밖).
- **SENDING 상태에서 워커 장애**: claim 후 WMS 호출 직전/직후 죽으면 SENDING 에 영원히 멈출 수 있다. → SENDING 타임아웃 후 재claim(보상) 정책 필요.
- **WMS 성공 후 DB 상태 update 실패**: WMS 는 받았는데 SENT 기록 실패 → 재시도 시 중복 전송 위험. WMS 멱등키(orderId)로 방어 가정.
- 재시도 시 중복 전송: WMS 가 orderId 기준 멱등이어야 안전.

### 아직 해결하지 않은 것
- UNKNOWN/SENDING 정체 자동 해소, WMS 멱등 보장의 구체화. (Commit 6에서 전 구간 실패/복구를 표로 정리)

### 다음 커밋 후보
- Commit 6: 전 구간 실패/복구 시나리오 표 + 최종 시퀀스 다이어그램 + 짧은 트랜잭션 구조 장단점.

---

## Commit 6. 실패/복구 시나리오 문서화

### 이 커밋의 목적
구현보다 운영 판단을 정리한다. 전 구간 실패 시나리오, 최종 시퀀스 다이어그램, 짧은 트랜잭션 구조의 장단점, 실서비스 확장 항목을 남긴다.

### 이번 커밋에서 바꾼 점
- `docs/failure-scenarios.md` 신설:
  - 최종 Mermaid 시퀀스 다이어그램(주문 응답 경로 + 비동기 워커).
  - 실패 시나리오 표 10종(발생 위치 / 현재 방어 / 남는 리스크 / 운영 대응 / 다음 개선 후보).
  - 짧은 트랜잭션 구조의 장단점.
  - 실서비스 확장 시 추가 항목.

### 최종 트랜잭션 경계 (정리)
- 트랜잭션 없음: Redis 재고 선점/복구.
- 트랜잭션 밖: PG 승인/취소, WMS 호출.
- 짧은 트랜잭션 안: 주문 / 결제 / 재고 확정 이력 / 출고 요청 이력(PENDING).
- 별도 워커: 출고 요청 조건부 claim + WMS 전송 + 상태 반영.

### 결론
"정답 아키텍처"가 아니라, 각 단계에서 DB 커넥션 점유·외부 RTT·실패 시 어긋나는 자원(돈/재고/주문)·중복·timeout·commit 전후 책임을 명시적으로 다룬 구조다. 부분 실패와 최종 일관성을 받아들이는 대신, 상태와 조건부 update 로 그것을 다룰 수 있게 만들었다.
