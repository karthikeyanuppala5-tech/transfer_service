package com.bank.transfer_service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

@Service
public class LockService {

    private final StringRedisTemplate redisTemplate;

    public LockService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public String acquireLock(String key, Duration ttl) {
        String token = UUID.randomUUID().toString();

        Boolean success = redisTemplate.opsForValue()
                .setIfAbsent(key, token, ttl); // SETNX with TTL

        return Boolean.TRUE.equals(success) ? token : null;
    }

    public void releaseLock(String key, String token) {
        String current = redisTemplate.opsForValue().get(key);
        if (token != null && token.equals(current)) {
            redisTemplate.delete(key);
        }
    }
}


/*
- key → e.g. lock:account:101
- token → random value so only the owner can release the lock
- ttl → safety timeout (e.g., 5 seconds) to avoid deadlocks
- setIfAbsent → atomic “set if not exists” (SETNX)
 */