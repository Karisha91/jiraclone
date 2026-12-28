package com.ivan.jiraclone;

import com.ivan.jiraclone.service.RateLimitService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

/** Five tries a minute from one address, whatever the visitor writes in the headers. */
class LoginLimitTest {

    private static MockHttpServletRequest from(String address, String header, String value) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(address);
        request.addHeader(header, value);
        return request;
    }

    @Test
    void withoutAProxyNoHeaderIsTrusted() {
        RateLimitService limit = new RateLimitService("");
        for (int i = 0; i < 5; i++) {
            assertTrue(limit.allowRequest(from("203.0.113.7", "X-Forwarded-For", "10.0.0." + i)));
        }
        assertFalse(limit.allowRequest(from("203.0.113.7", "X-Forwarded-For", "10.0.0.99")));
        assertFalse(limit.allowRequest(from("203.0.113.7", "X-Real-IP", "10.0.0.99")));
        assertTrue(limit.allowRequest(from("203.0.113.8", "X-Forwarded-For", "10.0.0.0")), "Someone else can still log in");
    }

    @Test
    void behindAProxyOnlyItsOwnHeaderIsTrusted() {
        RateLimitService limit = new RateLimitService("X-Real-IP");
        for (int i = 0; i < 6; i++) {
            MockHttpServletRequest request = from("100.64.0.2", "X-Real-IP", "203.0.113.7");
            request.addHeader("X-Forwarded-For", "10.0.0." + i);
            assertEquals(i < 5, limit.allowRequest(request));
        }
        assertTrue(limit.allowRequest(from("100.64.0.2", "X-Real-IP", "203.0.113.8")), "Someone else can still log in");
    }
}
