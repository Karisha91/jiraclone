package com.ivan.jiraclone.service;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final String clientIpHeader;

    public RateLimitService(@Value("${app.client-ip-header}") String clientIpHeader) {
        this.clientIpHeader = clientIpHeader;
    }

    /** Login, register and password reset: 5 tries a minute from one address. */
    public boolean allowRequest(HttpServletRequest request) {
        return tryConsume("ip:" + clientIp(request), 5, Duration.ofMinutes(1));
    }

    /** At most 3 reset emails an hour to one address, wherever the requests come from. */
    public boolean allowPasswordReset(String email) {
        return tryConsume("reset:" + email.trim().toLowerCase(Locale.ROOT), 3, Duration.ofHours(1));
    }

    private boolean tryConsume(String key, long tries, Duration period) {
        return buckets.computeIfAbsent(key, k -> Bucket.builder().addLimit(Bandwidth.simple(tries, period)).build())
                .tryConsume(1);
    }

    /**
     * Anyone can send any X-Forwarded-For, so that header is never used.
     * Behind a proxy, CLIENT_IP_HEADER names the one header that the proxy itself always overwrites.
     */
    private String clientIp(HttpServletRequest request) {
        String address = clientIpHeader.isBlank() ? null : request.getHeader(clientIpHeader);
        return address == null || address.isBlank() ? request.getRemoteAddr() : address.trim();
    }
}
