-- 재고 선점 복구 (원자적, 멱등). 결제 실패/보상 시 선점했던 수량을 되돌린다.
-- KEYS[1] = stock:{productId}
-- KEYS[2] = reservation:{orderId}
-- 반환: 1=복구함, 0=복구할 선점 없음(이미 만료/복구됨 → 멱등)

local qty = redis.call('GET', KEYS[2])
if qty == false then
  return 0
end

redis.call('INCRBY', KEYS[1], tonumber(qty))
redis.call('DEL', KEYS[2])
return 1
