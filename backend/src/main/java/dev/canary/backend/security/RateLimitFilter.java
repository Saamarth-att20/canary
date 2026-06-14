package dev.canary.backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.canary.backend.audit.ClientIp;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight token-bucket rate limiter for abuse-prone endpoints.
 *
 * Buckets are keyed by (client-ip + path-class). Two classes are limited:
 *   - auth   (/api/v1/auth/login, /signup): tight, to blunt credential stuffing
 *   - webhook (/api/v1/webhooks/**):         higher, to absorb bursts but cap floods
 *
 * NOTE (scaling): this is an in-process limiter — each app instance has its own
 * buckets. For a multi-instance deployment behind a load balancer you'd move this
 * to a shared store (e.g. Redis with a token-bucket Lua script, or Bucket4j +
 * its distributed backends). Documented in SECURITY.md. For a single instance it
 * is effective and dependency-free.
 *
 * @author Saamarth Attray
 */
@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {

    private record Bucket(double tokens, long lastRefillNanos) {}

    private static final class Limit {
        final int capacity;
        final double refillPerSecond;
        Limit(int capacity, double refillPerSecond) {
            this.capacity = capacity; this.refillPerSecond = refillPerSecond;
        }
    }

    // capacity = max burst; refill = sustained rate
    private static final Limit AUTH_LIMIT = new Limit(10, 0.2);     // ~12/min sustained, burst 10
    private static final Limit WEBHOOK_LIMIT = new Limit(120, 20);  // 20/s sustained, burst 120

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {

        Limit limit = limitFor(req);
        if (limit == null) {
            chain.doFilter(req, res);
            return;
        }

        String key = ClientIp.from(req) + "|" + req.getServletPath();
        if (!tryConsume(key, limit)) {
            tooManyRequests(res);
            return;
        }
        chain.doFilter(req, res);
    }

    private Limit limitFor(HttpServletRequest req) {
        String p = req.getServletPath();
        if (p == null) return null;
        if (p.equals("/api/v1/auth/login") || p.equals("/api/v1/auth/signup")) return AUTH_LIMIT;
        if (p.startsWith("/api/v1/webhooks/")) return WEBHOOK_LIMIT;
        return null; // not rate-limited
    }

    private boolean tryConsume(String key, Limit limit) {
        long now = System.nanoTime();
        // Use a sentinel: track whether this compute actually consumed a token.
        boolean[] consumed = {false};
        buckets.compute(key, (k, b) -> {
            double tokens;
            if (b == null) {
                tokens = limit.capacity;
            } else {
                double elapsedSec = (now - b.lastRefillNanos()) / 1_000_000_000.0;
                tokens = Math.min(limit.capacity, b.tokens() + elapsedSec * limit.refillPerSecond);
            }
            if (tokens >= 1.0) {
                consumed[0] = true;
                return new Bucket(tokens - 1.0, now);
            }
            return new Bucket(tokens, now);
        });
        return consumed[0];
    }

    private void tooManyRequests(HttpServletResponse res) throws IOException {
        res.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(res.getWriter(), Map.of(
            "error", "RATE_LIMITED",
            "message", "Too many requests. Please slow down and try again shortly."
        ));
    }
}
