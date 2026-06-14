package dev.canary.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Per-API-key token bucket rate limiter for agent-facing endpoints (/v1/**).
 * Two limits: burst (120/60s) and anthropic cap (20/60s on AI paths).
 * @author Saamarth Attray
 */
@Slf4j
@Component
public class AgentApiKeyFilter extends OncePerRequestFilter {

    private static final String API_KEY_HEADER      = "X-Canary-Api-Key";
    private static final String AGENT_PATH_PREFIX   = "/v1/";
    private static final int    BURST_LIMIT         = 120;
    private static final long   BURST_WINDOW_MS     = 60_000L;
    private static final int    ANTHROPIC_CAP       = 20;
    private static final long   ANTHROPIC_WINDOW_MS = 60_000L;

    private final ConcurrentHashMap<String, TokenBucket> burstBuckets     = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TokenBucket> anthropicBuckets = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !request.getRequestURI().startsWith(AGENT_PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String apiKey = request.getHeader(API_KEY_HEADER);
        if (apiKey == null || apiKey.isBlank()) {
            chain.doFilter(request, response);
            return;
        }
        TokenBucket burst = burstBuckets.computeIfAbsent(apiKey, k -> new TokenBucket(BURST_LIMIT, BURST_WINDOW_MS));
        if (!burst.tryConsume()) {
            log.warn("Burst limit exceeded key={}... path={}", apiKey.substring(0, Math.min(8, apiKey.length())), request.getRequestURI());
            reject(response, "burst");
            return;
        }
        if (isAnthropicPath(request)) {
            TokenBucket anth = anthropicBuckets.computeIfAbsent(apiKey, k -> new TokenBucket(ANTHROPIC_CAP, ANTHROPIC_WINDOW_MS));
            if (!anth.tryConsume()) {
                log.warn("Anthropic cap exceeded key={}... path={}", apiKey.substring(0, Math.min(8, apiKey.length())), request.getRequestURI());
                reject(response, "anthropic_cap");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private boolean isAnthropicPath(HttpServletRequest req) {
        String uri = req.getRequestURI();
        if (uri.startsWith("/v1/explain")) return true;
        if (uri.startsWith("/v1/risk")) return "true".equalsIgnoreCase(req.getParameter("analysis"));
        return false;
    }

    private void reject(HttpServletResponse response, String limitType) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"rate_limit_exceeded\",\"limit_type\":\"" + limitType + "\"}");
    }

    private static final class TokenBucket {
        private final int  limit;
        private final long windowMs;
        private final AtomicInteger count       = new AtomicInteger(0);
        private final AtomicLong    windowStart = new AtomicLong(Instant.now().toEpochMilli());

        TokenBucket(int limit, long windowMs) { this.limit = limit; this.windowMs = windowMs; }

        boolean tryConsume() {
            long now = Instant.now().toEpochMilli(), start = windowStart.get();
            if (now - start >= windowMs && windowStart.compareAndSet(start, now)) count.set(0);
            return count.incrementAndGet() <= limit;
        }
    }
}
