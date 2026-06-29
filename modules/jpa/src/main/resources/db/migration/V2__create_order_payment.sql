-- Commit 1: 가장 단순한 주문/결제 흐름에 필요한 테이블.
-- product(재고/가격), orders(주문), payment(결제). 재고 차감/확정은 아직 다루지 않는다(Commit 2~3).

create table product (
    id          bigint       not null auto_increment,
    name        varchar(255) not null,
    price       bigint       not null,
    stock       int          not null,
    created_at  datetime(6)  not null,
    updated_at  datetime(6)  not null,
    deleted_at  datetime(6)  null,
    primary key (id)
);

create table orders (
    id          bigint       not null auto_increment,
    order_id    varchar(64)  not null,
    product_id  bigint       not null,
    quantity    int          not null,
    amount      bigint       not null,
    status      varchar(32)  not null,
    created_at  datetime(6)  not null,
    updated_at  datetime(6)  not null,
    deleted_at  datetime(6)  null,
    primary key (id),
    constraint uq_orders_order_id unique (order_id)
);

create table payment (
    id                 bigint       not null auto_increment,
    order_id           varchar(64)  not null,
    pg_transaction_id  varchar(128) null,
    amount             bigint       not null,
    status             varchar(32)  not null,
    approved_at        datetime(6)  null,
    created_at         datetime(6)  not null,
    updated_at         datetime(6)  not null,
    deleted_at         datetime(6)  null,
    primary key (id),
    constraint uq_payment_order_id unique (order_id)
);

-- 시드 상품 (id = 1)
insert into product (name, price, stock, created_at, updated_at)
values ('한정판 운동화', 100000, 100, now(6), now(6));
