package dev.canary.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Enforces ApiKeyScope on every /v1/** endpoint.
 * Reads the resolved scope from request attribute set by JwtAuthFilter.
 * /v1/act requires ACT; /v1/services requires READ_WRITE; everything else requires READ.
 * @author Saamarth Attray
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScopeEnforcementFilter extends OncePerRequestFilter {

    public static final String SCOPE_ATTRIBUTE = "canary.api_key.scope";

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/v1/");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        Object raw = request.getAttribute(SCOPE_ATTRIBUTE);
        ApiKeyScope scope = (raw instanceof ApiKeyScope s) ? s : ApiKeyScope.READ;
        String uri = request.getRequestURI();

        if (!hasScope(uri, scope)) {
            log.warn("Scope denied: scope={} path={}", scope, uri);
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"insufficient_scope\",\"required\":\"" + required(uri) + "\",\"actual\":\"" + scope + "\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean hasScope(String uri, ApiKeyScope scope) {
        if (uri.startsWith("/v1/act"))      return scope.canAct();
        if (uri.startsWith("/v1/services")) return scope.canWrite();
        return scope.canRead();
    }

    private String required(String uri) {
        if (uri.startsWith("/v1/act"))      return "ACT";
        if (uri.startsWith("/v1/services")) return "READ_WRITE";
        return "READ";
    }
}
