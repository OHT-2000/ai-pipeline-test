package com.marketplace.identity.api;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Refresh cookie: HttpOnly and SameSite=Lax are fixed; Secure is configurable only so the local POC
 * works over plain HTTP (FEAT-003 section 7).
 */
@Component
public class RefreshCookie {

    private final String name;
    private final boolean secure;
    private final int ttlDays;

    public RefreshCookie(@Value("${app.refresh.cookie-name:marketplace_refresh}") String name,
                         @Value("${app.refresh.cookie-secure:true}") boolean secure,
                         @Value("${app.refresh.ttl-days:14}") int ttlDays) {
        this.name = name;
        this.secure = secure;
        this.ttlDays = ttlDays;
    }

    public ResponseCookie issue(String value) {
        return base(value).maxAge(Duration.ofDays(ttlDays)).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    public String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/api/v1/auth");
    }
}
