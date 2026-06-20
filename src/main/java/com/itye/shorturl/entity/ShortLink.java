package com.itye.shorturl.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ShortLink {

    private Long id;

    private String code;

    private String originalUrl;

    private LocalDateTime createdAt;

    private LocalDateTime expiresAt;

    private Long visitCount;

    private Boolean enabled;
}
