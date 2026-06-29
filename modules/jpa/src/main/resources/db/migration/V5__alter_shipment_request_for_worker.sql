-- Commit 5: 워커가 출고를 전송/추적하기 위한 컬럼.
-- wms_shipment_id: WMS 가 돌려준 출고 식별자(성공 시).
-- attempt_count:   전송 시도 횟수(claim 마다 증가).
-- last_attempt_at: 마지막 시도 시각(UNKNOWN 재조회/운영 판단용).
alter table shipment_request
    add column wms_shipment_id varchar(128) null,
    add column attempt_count   int          not null default 0,
    add column last_attempt_at datetime(6)  null;
