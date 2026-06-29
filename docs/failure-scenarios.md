# 실패/복구 시나리오와 최종 구조

한정판매 주문/결제 POC 의 전 구간 실패 시나리오, 최종 트랜잭션 구조, 짧은 트랜잭션의 장단점, 실서비스 확장 시 추가할 것을 정리한다.

## 최종 구조 요약

- Redis 재고 선점: DB 트랜잭션 없음 (원자적 Lua)
- PG 결제 승인: DB 트랜잭션 밖 (Facade 조율)
- 주문/결제/재고 확정 이력/출고 요청 이력(PENDING) 저장: 짧은 DB 트랜잭션 (외부 RTT 0)
- WMS 출고 지시: 별도 워커가 조건부 claim 후 전송
- timeout/중복/재시도: 상태(enum)와 조건부 update 로 방어

## 최종 시퀀스 다이어그램

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant F as OrderFacade (no tx)
    participant R as Redis
    participant P as PG (mock)
    participant TX as OrderConfirmTxService (short tx)
    participant DB as MySQL
    participant W as ShipmentWorker (별도 프로세스)
    participant WMS as WMS (mock)

    C->>F: POST /orders {orderId, productId, qty}
    F->>R: reserve (Lua: 확인+차감, TTL)
    alt 재고 부족
        R-->>F: OUT_OF_STOCK
        F-->>C: 409
    else 이미 선점(멱등)
        R-->>F: ALREADY_RESERVED
        F->>DB: 기존 주문 조회(jOOQ)
        F-->>C: 기존 결과(중복 결제 없음)
    else 선점 성공
        R-->>F: RESERVED
        F->>P: approve(orderId, amount)   %% 트랜잭션 밖
        alt PG 실패/timeout
            P-->>F: error
            F->>R: release (선점 복구)
            F-->>C: 502
        else PG 승인
            P-->>F: pgTxId
            F->>TX: confirm(...)            %% 짧은 트랜잭션 시작
            TX->>DB: insert order/payment/stock_confirm/shipment_request(PENDING)
            alt DB 저장 실패
                DB-->>TX: error (rollback)
                TX-->>F: throw
                F->>P: cancel(pgTxId)        %% 보상
                F->>R: release
                F-->>C: 500
            else DB commit
                DB-->>TX: ok
                TX-->>F: result
                F-->>C: 200 (PAYMENT_COMPLETED)
            end
        end
    end

    Note over W,WMS: 결제 응답 경로와 분리된 비동기 처리
    W->>DB: PENDING 조회
    W->>DB: PENDING->SENDING 조건부 claim (1행만 성공)
    W->>WMS: requestShipment(...)
    alt 성공
        WMS-->>W: wmsShipmentId
        W->>DB: status=SENT
    else timeout
        WMS-->>W: timeout
        W->>DB: status=UNKNOWN (미확정)
    else 실패
        WMS-->>W: error
        W->>DB: status=FAILED_RETRYABLE
    end
```

## 실패 시나리오 표

| # | 시나리오 | 발생 위치 | 현재 방어 방식 | 남는 리스크 | 운영 대응 | 다음 개선 후보 |
|---|---|---|---|---|---|---|
| 1 | PG 승인 전 실패 | Facade, PG 승인 직전/호출 중 | DB 트랜잭션 시작 전이라 DB 영향 없음. Redis 선점만 했다면 `release` 로 복구 | 선점 복구 호출 자체가 실패하면 재고 일시 과소(보수적) | TTL 만료로 자동 회수 대기, 모니터링 | 선점 복구 실패도 재처리 큐로 |
| 2 | PG 승인 timeout | Facade → PG | connection timeout 1분 한도. 예외로 처리해 `release` 후 사용자 실패 응답 | timeout 인데 실제로는 승인됐을 수 있음(미확정) → 유령 결제 | PG 거래 조회/대사(reconciliation) 배치 | timeout 을 UNKNOWN 결제로 분리 + 대사 자동화 |
| 3 | PG 승인 성공 후 DB 저장 실패 | Facade → ConfirmTx | `catch` 에서 PG `cancel` 보상 + Redis `release` | 보상(취소)마저 실패 가능 | `compensation_log`(PENDING) 재처리 | 트랜잭셔널 아웃박스로 보상 보장 |
| 4 | DB commit 성공 후 응답 실패 | Facade → Client(네트워크) | 주문은 확정됨. 멱등 키(orderId)로 재요청 시 기존 결과 반환 | 클라이언트가 결과를 모름 → 재시도 | 멱등 재요청으로 동일 결과 수신 | 결과 조회 API + 클라이언트 재시도 가이드 |
| 5 | Redis 선점 후 사용자 이탈 | Redis | `reservation:{orderId}` TTL 만료로 재고 자동 회수 | TTL 동안 재고 과소 노출 | TTL 길이 튜닝 | 결제 시작/이탈 신호로 조기 release |
| 6 | WMS timeout | Worker → WMS | 실패가 아니라 `UNKNOWN` 으로 분리(중복 출고 방지) | UNKNOWN 자동 해소 주체 없음 | WMS 출고 조회로 UNKNOWN 확정 | UNKNOWN 재조회 루프 + 멱등 재전송 |
| 7 | WMS 성공 후 DB 상태 update 실패 | Worker | 다음 폴링에서 SENDING/UNKNOWN 으로 남아 재처리 | 재전송 시 중복 출고 가능 | WMS orderId 멱등으로 중복 무시 | WMS 멱등키 표준화 + 응답 캐싱 |
| 8 | 워커 중복 실행 | Worker(다중 인스턴스) | `PENDING->SENDING` 조건부 update 로 1행만 claim | claim 후 처리 중 죽으면 SENDING 정체 | SENDING 타임아웃 재claim | 가시성 타임아웃(visibility timeout) 도입 |
| 9 | 서버 재시작 | 전 구간 | 출고 요청은 PENDING 으로 영속화돼 유실 없음. Redis 선점은 TTL 안전망 | in-flight 트랜잭션은 롤백되어 부분 상태 없음 | 재시작 후 워커가 PENDING 재개 | 헬스체크 + 그레이스풀 셧다운 |
| 10 | 재시도 중복 전송 | Client 재요청 / Worker 재전송 | orderId 멱등(주문) + reservation 멱등(재고) + 조건부 claim(출고) | WMS 멱등은 가정에 의존 | 중복 감지 로그/알람 | 전 구간 멱등키 일관 적용 + dedup 저장소 |

## 짧은 트랜잭션 구조의 장단점

장점
- DB 커넥션 점유 시간이 외부 RTT 와 분리된다 → 커넥션 풀 고갈/락 경합 위험 감소.
- 외부(PG/WMS) 지연·장애가 트랜잭션 시간으로 전파되지 않는다.
- 실패 지점이 상태로 드러나 보상·재처리가 가능하다(부분 실패를 다룬다).
- 출고 같은 후행 작업을 비동기로 분리해 응답 지연을 낮춘다.

단점/비용
- 부분 실패 구간이 늘어난다(PG 성공+DB 실패 등) → 보상 로직과 운영 이력이 필요.
- 최종 일관성(eventual consistency)으로 바뀐다 → "완료"의 의미가 단계별로 나뉜다.
- 멱등 키, 조건부 update, 상태 머신 등 부수 장치가 늘어 코드/운영 복잡도가 올라간다.
- 모니터링/대사(reconciliation) 없이는 UNKNOWN·정체 상태가 방치될 수 있다.

## 실서비스로 확장할 때 추가할 것

- PG/WMS 실제 연동 + 거래 조회/대사(reconciliation) 배치 (timeout·UNKNOWN 확정).
- 트랜잭셔널 아웃박스 + 메시지 브로커(Kafka 등)로 출고 이벤트 전달 보장.
- 워커: 가시성 타임아웃(SENDING 정체 재claim), 지수 백오프 재시도, DLQ.
- Redis: 재고 권위 운영(웜업/리빌드 정책), 고가용성, 선점·DB 정합 점검.
- 멱등키 전 구간 표준화 + dedup 저장소.
- 관측성: 상태별 카운트/지연 메트릭, UNKNOWN/FAILED 알람, 분산 추적.
- 결제/재고/주문 상태 정합을 주기적으로 점검하는 대사 잡.
