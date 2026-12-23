package com.vendora.catalog.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Duration;

/** With S3 the addresses stay {@code /uploads/...}; the CDN serves the bucket under the same path. */
@RestController
@ConditionalOnProperty(name = "app.storage.type", havingValue = "s3")
public class UploadRedirectController {

    private final String publicBaseUrl;

    public UploadRedirectController(@Value("${app.storage.public-base-url}") String publicBaseUrl) {
        Assert.hasText(publicBaseUrl, "app.storage.type=s3 needs app.storage.public-base-url");
        this.publicBaseUrl = StringUtils.trimTrailingCharacter(publicBaseUrl, '/');
    }

    @GetMapping("/uploads/**")
    public ResponseEntity<Void> redirect(HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(publicBaseUrl + request.getRequestURI()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                .build();
    }
}
