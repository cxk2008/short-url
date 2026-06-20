package com.itye.shorturl.pojo.dto;

import java.time.LocalDateTime;

public record CreateShortLinkResponse(
        String code,
        String shortUrl,
        String originalUrl,
        LocalDateTime expiresAt
) {
}
