-- Commit 4: 출고 요청 이력(미전송).
-- 결제 완료 후 "출고를 보내야 한다"는 사실을, 주문 확정과 같은 트랜잭션에 PENDING 으로 남긴다.
-- 이렇게 해야 결제 완료 직후 서버가 죽어도 출고 이벤트가 유실되지 않는다(워커가 나중에 집어간다).
-- WMS 호출 자체는 이 트랜잭션 밖(Commit 5 워커)에서 처리한다.

create table shipment_request (
    id          bigint       not null auto_increment,
    order_id    varchar(64)  not null,
    product_id  bigint       not null,
    quantity    int          not null,
    status      varchar(32)  not null,
    created_at  datetime(6)  not null,
    updated_at  datetime(6)  not null,
    deleted_at  datetime(6)  null,
    primary key (id),
    constraint uq_shipment_request_order_id unique (order_id)
);
