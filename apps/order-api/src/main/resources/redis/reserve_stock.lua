-- 재고 선점 (원자적). Redis 단일 스레드 + Lua 원자성으로 "재고 확인 + 차감"을 한 번에 처리한다.
-- KEYS[1] = stock:{productId}
-- KEYS[2] = reservation:{orderId}
-- ARGV[1] = quantity
-- ARGV[2] = ttlSeconds        (선점 TTL: 결제 이탈/장애 시 자동 회수)
-- ARGV[3] = initialStock      (stock 키가 없을 때 DB 값으로 초기화)
-- 반환: 1=선점 성공, 2=이미 선점됨(멱등), -1=재고 부족

-- 멱등: 같은 orderId 가 이미 선점했다면 중복 차감하지 않는다.
if redis.call('EXISTS', KEYS[2]) == 1 then
  return 2
end

-- stock 키가 없으면 DB 재고로 1회 초기화 (POC: best-effort warm-up)
if redis.call('EXISTS', KEYS[1]) == 0 then
  redis.call('SET', KEYS[1], ARGV[3])
end

local stock = tonumber(redis.call('GET', KEYS[1]))
local qty = tonumber(ARGV[1])
if stock < qty then
  return -1
end

redis.call('DECRBY', KEYS[1], qty)
redis.call('SET', KEYS[2], qty, 'EX', tonumber(ARGV[2]))
return 1
