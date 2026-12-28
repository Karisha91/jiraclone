package com.ivan.jiraclone.service;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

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

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        return forwarded == null || forwarded.isEmpty() ? request.getRemoteAddr() : forwarded;
    }
}
