package com.interviewcoach.web;

import com.interviewcoach.config.TokenBucketLimiter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Per-client-IP rate limit on POST /api/**. Protects the (free-tier) Groq quota. */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final TokenBucketLimiter limiter;

    public RateLimitInterceptor(TokenBucketLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // SSE responses trigger an ASYNC re-dispatch; don't count (or block) that second pass.
        if (request.getDispatcherType() == DispatcherType.ASYNC || !"POST".equals(request.getMethod())) {
            return true;
        }
        if (limiter.tryAcquire(clientKey(request))) {
            return true;
        }
        response.setStatus(429);
        response.setHeader("Retry-After", "10");
        response.setContentType("application/json");
        response.getOutputStream().write(
                "{\"title\":\"Too Many Requests\",\"status\":429,\"detail\":\"Rate limit exceeded. Please wait a few seconds and try again.\"}"
                        .getBytes(StandardCharsets.UTF_8));
        return false;
    }

    /** Behind Render's proxy the real client IP is the first X-Forwarded-For entry. */
    private static String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
