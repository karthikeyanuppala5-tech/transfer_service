package com.bank.transfer_service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class IdempotencyService {

    private final StringRedisTemplate redisTemplate;

    public IdempotencyService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean reserveKey(String idempotencyKey) {
        String redisKey = "idempotency:" + idempotencyKey;

        Boolean created = redisTemplate.opsForValue()
                .setIfAbsent(redisKey, "PROCESSING", Duration.ofMinutes(10));

        return Boolean.TRUE.equals(created);
    }

    public void storeResult(String idempotencyKey, String responseJson) {
        String redisKey = "idempotency:" + idempotencyKey;
        redisTemplate.opsForValue()
                .set(redisKey, responseJson, Duration.ofHours(24));
    }

    public String getStoredResult(String idempotencyKey) {
        String redisKey = "idempotency:" + idempotencyKey;
        String value = redisTemplate.opsForValue().get(redisKey);

        if (value == null || "PROCESSING".equals(value)) {
            return null;
        }
        return value;
    }
}


//- This prevents duplicate transfers.
//- First request → reserves key → runs transfer → stores result.
//- Second request with same key → returns stored result → no double debit.
