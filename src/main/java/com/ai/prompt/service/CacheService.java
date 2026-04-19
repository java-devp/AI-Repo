package com.ai.prompt.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Optional;

@Service
@Slf4j
public class CacheService {

    private final Optional<RedisTemplate<String, String>> redisTemplate;

    @Value("${cache.enabled:true}")
    private boolean cacheEnabled;

    @Value("${cache.ttl-hours:1}")
    private int ttlHours;

    @Value("${cache.max-temperature:0.3}")
    private double maxTemperatureForCaching;

    /**
     * Constructor with optional RedisTemplate - makes Redis optional
     */
    public CacheService(Optional<RedisTemplate<String, String>> redisTemplate) {
        this.redisTemplate = redisTemplate;
        if (redisTemplate.isPresent()) {
            log.info("CacheService initialized with Redis enabled");
        } else {
            log.warn("CacheService initialized WITHOUT Redis - caching will be disabled");
        }
    }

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
     * Returns null if Redis is unavailable.
     */
    public String getCachedResponse(String cacheKey) {
        if (!cacheEnabled || !redisTemplate.isPresent()) {
            log.debug("Cache disabled or Redis unavailable, skipping cache lookup for key: {}", cacheKey);
            return null;
        }

        try {
            String cached = redisTemplate.get().opsForValue().get(cacheKey);
            if (cached != null) {
                log.info("Cache HIT for key: {}", cacheKey);
            } else {
                log.info("Cache MISS for key: {}", cacheKey);
            }
            return cached;
        } catch (Exception e) {
            log.warn("Redis error during cache lookup (caching disabled): {}", e.getMessage());
            return null; // Gracefully return null if Redis is unavailable
        }
    }

    /**
     * Caches the response with TTL, but only if temperature allows caching.
     * Silently fails if Redis is unavailable.
     */
    public void cacheResponse(String cacheKey, String response, double temperature) {
        if (!cacheEnabled || !redisTemplate.isPresent()) {
            log.debug("Cache disabled or Redis unavailable, skipping cache storage for key: {}", cacheKey);
            return;
        }

        if (temperature > maxTemperatureForCaching) {
            log.debug("Temperature {} > {}, skipping cache for key: {}", temperature, maxTemperatureForCaching, cacheKey);
            return;
        }

        try {
            redisTemplate.get().opsForValue().set(cacheKey, response, Duration.ofHours(ttlHours));
            log.info("Cached response for key: {} with TTL: {} hours", cacheKey, ttlHours);
        } catch (Exception e) {
            log.warn("Redis error during cache storage (continuing without cache): {}", e.getMessage());
            // Silently fail - application continues to work
        }
    }

    /**
     * Manually invalidates a cache entry.
     */
    public void invalidateCache(String cacheKey) {
        if (!redisTemplate.isPresent()) {
            log.debug("Redis unavailable, cache invalidation skipped for key: {}", cacheKey);
            return;
        }

        try {
            Boolean deleted = redisTemplate.get().delete(cacheKey);
            log.info("Cache invalidation for key: {}, deleted: {}", cacheKey, deleted);
        } catch (Exception e) {
            log.warn("Redis error during cache invalidation: {}", e.getMessage());
        }
    }

    /**
     * Clears all LLM cache entries (use with caution).
     */
    public void clearAllCache() {
        if (!redisTemplate.isPresent()) {
            log.debug("Redis unavailable, cache clear skipped");
            return;
        }

        try {
            redisTemplate.get().getConnectionFactory().getConnection().flushAll();
            log.info("All cache cleared");
        } catch (Exception e) {
            log.warn("Redis error during cache clear: {}", e.getMessage());
        }
    }
}
