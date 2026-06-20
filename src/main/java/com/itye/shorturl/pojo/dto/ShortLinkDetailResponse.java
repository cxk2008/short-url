package com.itye.shorturl.pojo.dto;

import java.time.LocalDateTime;

public record ShortLinkDetailResponse(
        Long id,
        String code,
        String shortUrl,
        String originalUrl,
        LocalDateTime createdAt,
        LocalDateTime expiresAt,
        Long visitCount,
        Boolean enabled
) {
}
