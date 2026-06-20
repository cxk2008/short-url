package com.itye.shorturl.pojo.dto;

import java.time.LocalDateTime;

public record CreateShortLinkRequest(
        String url,
        LocalDateTime expiresAt
) {
}
