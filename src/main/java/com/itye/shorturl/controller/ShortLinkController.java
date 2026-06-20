package com.itye.shorturl.controller;

import com.itye.shorturl.entity.ShortLink;
import com.itye.shorturl.pojo.dto.CreateShortLinkRequest;
import com.itye.shorturl.pojo.dto.CreateShortLinkResponse;
import com.itye.shorturl.pojo.dto.ShortLinkDetailResponse;
import com.itye.shorturl.service.ShortLinkService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
public class ShortLinkController {

    private final ShortLinkService shortLinkService;

    public ShortLinkController(ShortLinkService shortLinkService) {
        this.shortLinkService = shortLinkService;
    }

    @PostMapping("/api/short-links")
    public CreateShortLinkResponse create(@RequestBody CreateShortLinkRequest request, HttpServletRequest servletRequest) {
        ShortLink shortLink = shortLinkService.create(request.url(), request.expiresAt());
        String shortUrl = buildShortUrl(servletRequest, shortLink.getCode());

        return new CreateShortLinkResponse(
                shortLink.getCode(),
                shortUrl,
                shortLink.getOriginalUrl(),
                shortLink.getExpiresAt()
        );
    }

    @GetMapping("/api/short-links/{code}")
    public ShortLinkDetailResponse detail(@PathVariable String code, HttpServletRequest servletRequest) {
        ShortLink shortLink = shortLinkService.getDetail(code);
        return new ShortLinkDetailResponse(
                shortLink.getId(),
                shortLink.getCode(),
                buildShortUrl(servletRequest, shortLink.getCode()),
                shortLink.getOriginalUrl(),
                shortLink.getCreatedAt(),
                shortLink.getExpiresAt(),
                shortLink.getVisitCount(),
                shortLink.getEnabled()
        );
    }

    @GetMapping("/{code}")
    public ResponseEntity<Void> redirect(@PathVariable String code) {
        String originalUrl = shortLinkService.resolveOriginalUrl(code);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(originalUrl))
                .build();
    }

    private String buildShortUrl(HttpServletRequest servletRequest, String code) {
        return servletRequest.getRequestURL()
                .substring(0, servletRequest.getRequestURL().length() - servletRequest.getRequestURI().length())
                + "/" + code;
    }
}
