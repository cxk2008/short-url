package com.itye.shorturl.pojo.cache;

import java.time.LocalDateTime;

public record ShortLinkCacheValue(
        String originalUrl,
        LocalDateTime expiresAt
) {

    public boolean isExpired() {
        return expiresAt != null && expiresAt.isBefore(LocalDateTime.now());
    }
}
