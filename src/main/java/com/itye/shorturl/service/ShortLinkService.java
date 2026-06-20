package com.itye.shorturl.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.itye.shorturl.algorithm.ShortCodeGenerator;
import com.itye.shorturl.entity.ShortLink;
import com.itye.shorturl.mapper.ShortLinkMapper;
import com.itye.shorturl.pojo.cache.ShortLinkCacheValue;
import com.itye.shorturl.util.BloomFilterManager;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.LocalDateTime;

@Service
public class ShortLinkService {

    private static final String CACHE_KEY_PREFIX = "short-link:";
    private static final int MAX_RETRY = 5;

    private final ShortLinkMapper shortLinkMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final BloomFilterManager bloomFilterManager;
    private final Cache<String, ShortLinkCacheValue> shortLinkLocalCache;
    private final ObjectMapper objectMapper;
    private final ShortCodeGenerator shortCodeGenerator;
    private final Counter redirectCounter;

    public ShortLinkService(
            ShortLinkMapper shortLinkMapper,
            StringRedisTemplate stringRedisTemplate,
            BloomFilterManager bloomFilterManager,
            Cache<String, ShortLinkCacheValue> shortLinkLocalCache,
            ObjectMapper objectMapper,
            ShortCodeGenerator shortCodeGenerator,
            MeterRegistry meterRegistry
    ) {
        this.shortLinkMapper = shortLinkMapper;
        this.stringRedisTemplate = stringRedisTemplate;
        this.bloomFilterManager = bloomFilterManager;
        this.shortLinkLocalCache = shortLinkLocalCache;
        this.objectMapper = objectMapper;
        this.shortCodeGenerator = shortCodeGenerator;
        this.redirectCounter = Counter.builder("short_url_redirect")
                .description("Total short link redirects")
                .register(meterRegistry);
    }

    @PostConstruct
    public void warmUpBloomFilter() {
        shortLinkMapper.findAllCodes().forEach(bloomFilterManager::put);
    }

    public ShortLink create(String originalUrl, LocalDateTime expiresAt) {
        validateUrl(originalUrl);

        for (int i = 0; i < MAX_RETRY; i++) {
            ShortLink shortLink = new ShortLink();
            shortLink.setCode(shortCodeGenerator.generate());
            shortLink.setOriginalUrl(originalUrl);
            shortLink.setExpiresAt(expiresAt);

            try {
                shortLinkMapper.insert(shortLink);
                bloomFilterManager.put(shortLink.getCode());
                cacheShortLink(shortLink);
                return shortLink;
            } catch (DuplicateKeyException ignored) {
                // Retry when the generated short code already exists.
            }
        }

        throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to generate short code");
    }

    public String resolveOriginalUrl(String code) {
        redirectCounter.increment();
        if (!bloomFilterManager.mightContain(code)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Short link not found");
        }

        ShortLinkCacheValue localCachedValue = shortLinkLocalCache.getIfPresent(code);
        if (localCachedValue != null && !localCachedValue.isExpired()) {
            shortLinkMapper.incrementVisitCount(code);
            return localCachedValue.originalUrl();
        }
        if (localCachedValue != null) {
            shortLinkLocalCache.invalidate(code);
        }

        String cacheKey = buildCacheKey(code);
        ShortLinkCacheValue redisCachedValue = getFromRedis(cacheKey);
        if (redisCachedValue != null && !redisCachedValue.isExpired()) {
            shortLinkLocalCache.put(code, redisCachedValue);
            shortLinkMapper.incrementVisitCount(code);
            return redisCachedValue.originalUrl();
        }
        if (redisCachedValue != null) {
            stringRedisTemplate.delete(cacheKey);
        }

        ShortLink shortLink = findAvailableByCode(code);
        cacheShortLink(shortLink);
        shortLinkMapper.incrementVisitCount(code);
        return shortLink.getOriginalUrl();
    }

    public ShortLink getDetail(String code) {
        return findByCodeOrThrow(code);
    }

    private ShortLink findAvailableByCode(String code) {
        ShortLink shortLink = findByCodeOrThrow(code);
        validateAvailable(shortLink);
        return shortLink;
    }

    private ShortLink findByCodeOrThrow(String code) {
        ShortLink shortLink = shortLinkMapper.findByCode(code);
        if (shortLink == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Short link not found");
        }
        return shortLink;
    }

    private void validateAvailable(ShortLink shortLink) {
        if (!Boolean.TRUE.equals(shortLink.getEnabled())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Short link is disabled");
        }
        if (shortLink.getExpiresAt() != null && shortLink.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Short link expired");
        }
    }

    private void validateUrl(String url) {
        if (url == null || url.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL is required");
        }

        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only http and https URLs are supported");
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL host is required");
            }
        } catch (URISyntaxException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid URL");
        }
    }

    private void cacheShortLink(ShortLink shortLink) {
        String cacheKey = buildCacheKey(shortLink.getCode());
        ShortLinkCacheValue cacheValue = new ShortLinkCacheValue(shortLink.getOriginalUrl(), shortLink.getExpiresAt());
        shortLinkLocalCache.put(shortLink.getCode(), cacheValue);
        if (shortLink.getExpiresAt() == null) {
            setToRedis(cacheKey, cacheValue, Duration.ofDays(30));
            return;
        }

        Duration ttl = Duration.between(LocalDateTime.now(), shortLink.getExpiresAt());
        if (!ttl.isNegative() && !ttl.isZero()) {
            setToRedis(cacheKey, cacheValue, ttl);
        }
    }

    private String buildCacheKey(String code) {
        return CACHE_KEY_PREFIX + code;
    }

    private ShortLinkCacheValue getFromRedis(String cacheKey) {
        String cachedValue = stringRedisTemplate.opsForValue().get(cacheKey);
        if (cachedValue == null) {
            return null;
        }

        try {
            return objectMapper.readValue(cachedValue, ShortLinkCacheValue.class);
        } catch (JsonProcessingException e) {
            stringRedisTemplate.delete(cacheKey);
            return null;
        }
    }

    private void setToRedis(String cacheKey, ShortLinkCacheValue cacheValue, Duration ttl) {
        try {
            stringRedisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(cacheValue), ttl);
        } catch (JsonProcessingException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to write short link cache");
        }
    }
}
