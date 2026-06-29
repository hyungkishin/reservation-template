-- Commit 2: PG 승인을 트랜잭션 밖으로 분리하면서 필요한 테이블.
-- stock_confirm_history: 주문 확정 트랜잭션 안에서 함께 저장되는 "재고 확정 이력".
-- compensation_log: PG 승인 성공 후 DB 저장 실패 → PG 취소(보상)까지 실패했을 때 남기는 운영/재처리 이력.

create table stock_confirm_history (
    id          bigint       not null auto_increment,
    order_id    varchar(64)  not null,
    product_id  bigint       not null,
    quantity    int          not null,
    created_at  datetime(6)  not null,
    updated_at  datetime(6)  not null,
    deleted_at  datetime(6)  null,
    primary key (id),
    constraint uq_stock_confirm_order_id unique (order_id)
);

create table compensation_log (
    id                 bigint       not null auto_increment,
    order_id           varchar(64)  not null,
    pg_transaction_id  varchar(128) null,
    reason             varchar(500) null,
    status             varchar(32)  not null,
    created_at         datetime(6)  not null,
    updated_at         datetime(6)  not null,
    deleted_at         datetime(6)  null,
    primary key (id)
);
