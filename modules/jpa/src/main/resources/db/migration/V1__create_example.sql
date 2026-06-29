-- Commit 0 검증용 example 테이블.
-- 목적: 멀티모듈 + (JPA 쓰기 / jOOQ 조회) 하이브리드 + Flyway(스키마 단일 소스) + jOOQ codegen 파이프라인이
--       끝까지 동작하는지 확인하는 최소 슬라이스. 이후 커밋의 실제 도메인 테이블은 V2+ 로 추가한다.
create table example (
    id          bigint       not null auto_increment,
    name        varchar(255) not null,
    description varchar(255) not null,
    created_at  datetime(6)  not null,
    updated_at  datetime(6)  not null,
    deleted_at  datetime(6)  null,
    primary key (id)
);
