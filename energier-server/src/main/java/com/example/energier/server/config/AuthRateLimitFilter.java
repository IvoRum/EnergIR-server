package com.example.energier.server.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Process-local login/register brute-force brake; Nginx provides the public limit. */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {
    private static final int MAX_CLIENTS = 10_000;
    private record Bucket(int count, long resetAt) {}

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final int maxRequests;
    private final long windowMillis;

    public AuthRateLimitFilter(
            @Value("${security.auth-rate-limit.max:20}") int maxRequests,
            @Value("${security.auth-rate-limit.window-seconds:60}") long windowSeconds) {
        this.maxRequests = Math.max(1, maxRequests);
        this.windowMillis = Math.max(1, windowSeconds) * 1000L;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !"POST".equals(request.getMethod()) || !(
                "/api/vi/auth/authenticate".equals(path) || "/api/vi/auth/register".equals(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = System.currentTimeMillis();
        String key = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
        Bucket current = buckets.get(key);
        if (current == null || current.resetAt() <= now) {
            if (current == null && buckets.size() >= MAX_CLIENTS) {
                buckets.entrySet().removeIf(entry -> entry.getValue().resetAt() <= now);
                if (buckets.size() >= MAX_CLIENTS) {
                    reject(response);
                    return;
                }
            }
            buckets.put(key, new Bucket(1, now + windowMillis));
        } else if (current.count() >= maxRequests) {
            reject(response);
            return;
        } else {
            buckets.put(key, new Bucket(current.count() + 1, current.resetAt()));
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", "60");
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Too many authentication attempts\"}");
    }
}
