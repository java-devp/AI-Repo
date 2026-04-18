package com.ai.prompt.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class CacheService {

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${cache.enabled:true}")
    private boolean cacheEnabled;

    @Value("${cache.ttl-hours:1}")
    private int ttlHours;

    @Value("${cache.max-temperature:0.3}")
    private double maxTemperatureForCaching;

    /**
     * Generates a cache key using SHA-256 hash of normalized prompt, model, and temperature.
     * Normalization: trim and lowercase the prompt.
     */
    public String generateCacheKey(String prompt, String model, double temperature) {
        String normalizedPrompt = StringUtils.normalizeSpace(prompt).toLowerCase().trim();
        String keyData = normalizedPrompt + "|" + model + "|" + temperature;

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(keyData.getBytes());
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return "llm:" + hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            log.error("SHA-256 not available, using fallback", e);
            return "llm:" + keyData.hashCode(); // Fallback to simple hash
        }
    }

    /**
     * Retrieves cached response if available.
     */
    public String getCachedResponse(String cacheKey) {
        if (!cacheEnabled) {
            log.debug("Cache disabled, skipping cache lookup for key: {}", cacheKey);
            return null;
        }

        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            log.info("Cache HIT for key: {}", cacheKey);
        } else {
            log.info("Cache MISS for key: {}", cacheKey);
        }
        return cached;
    }

    /**
     * Caches the response with TTL, but only if temperature allows caching.
     */
    public void cacheResponse(String cacheKey, String response, double temperature) {
        if (!cacheEnabled) {
            log.debug("Cache disabled, skipping cache storage for key: {}", cacheKey);
            return;
        }

        if (temperature > maxTemperatureForCaching) {
            log.debug("Temperature {} > {}, skipping cache for key: {}", temperature, maxTemperatureForCaching, cacheKey);
            return;
        }

        redisTemplate.opsForValue().set(cacheKey, response, Duration.ofHours(ttlHours));
        log.info("Cached response for key: {} with TTL: {} hours", cacheKey, ttlHours);
    }

    /**
     * Manually invalidates a cache entry.
     */
    public void invalidateCache(String cacheKey) {
        Boolean deleted = redisTemplate.delete(cacheKey);
        log.info("Cache invalidation for key: {}, deleted: {}", cacheKey, deleted);
    }

    /**
     * Clears all LLM cache entries (use with caution).
     */
    public void clearAllCache() {
        // This is a simple implementation; in production, consider using Redis SCAN
        redisTemplate.keys("llm:*").forEach(key -> redisTemplate.delete(key));
        log.info("Cleared all LLM cache entries");
    }
}
