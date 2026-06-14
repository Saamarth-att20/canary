package dev.canary.backend.controller;

import dev.canary.backend.audit.AuditService;
import dev.canary.backend.audit.ClientIp;
import dev.canary.backend.auth.AuthPrincipal;
import dev.canary.backend.auth.AuthService;
import dev.canary.backend.auth.RefreshTokenService;
import dev.canary.backend.exception.BadRequestException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Authentication endpoints. Public per the security config — except /me, which
 * requires a valid token.
 *
 * Login and signup return a short-lived access token (JWT) plus a long-lived
 * refresh token; /refresh rotates the refresh token for a new access token.
 * Security-relevant events are audited.
 *
 * Postgres-only. The local profile is auth-free.
 *
 * @author Saamarth Attray
 */
@RestController
@RequestMapping("/api/v1/auth")
@Profile("postgres")
public class AuthController {

    private final AuthService auth;
    private final RefreshTokenService refreshTokens;
    private final AuditService audit;

    public AuthController(AuthService auth, RefreshTokenService refreshTokens, AuditService audit) {
        this.auth = auth;
        this.refreshTokens = refreshTokens;
        this.audit = audit;
    }

    public record SignupRequest(String email, String password, String orgName) {}
    public record LoginRequest(String email, String password) {}
    public record RefreshRequest(String refreshToken) {}

    @PostMapping("/signup")
    public Map<String, Object> signup(@RequestBody SignupRequest req, HttpServletRequest http) {
        var r = auth.signup(req.email(), req.password(), req.orgName());
        var refresh = refreshTokens.issue(r.userId(), r.tenantId());
        audit.success(r.tenantId(), r.userId(), "AUTH_SIGNUP", r.email(), ClientIp.from(http));
        return toResponse(r, refresh.rawToken());
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest req, HttpServletRequest http) {
        try {
            var r = auth.login(req.email(), req.password());
            var refresh = refreshTokens.issue(r.userId(), r.tenantId());
            audit.success(r.tenantId(), r.userId(), "AUTH_LOGIN", r.email(), ClientIp.from(http));
            return toResponse(r, refresh.rawToken());
        } catch (BadRequestException e) {
            audit.failure("unknown", null, "AUTH_LOGIN", req.email(), ClientIp.from(http));
            throw e;
        }
    }

    /** Exchange a valid refresh token for a new access token (and rotated refresh token). */
    @PostMapping("/refresh")
    public Map<String, Object> refresh(@RequestBody RefreshRequest req, HttpServletRequest http) {
        var result = refreshTokens.rotate(req.refreshToken());
        // Need role for the new JWT — re-issue via AuthService helper.
        String accessToken = auth.issueAccessToken(result.userId(), result.tenantId());
        audit.success(result.tenantId(), result.userId(), "AUTH_REFRESH", null, ClientIp.from(http));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("token", accessToken);
        body.put("refreshToken", result.next().rawToken());
        body.put("tenantId", result.tenantId());
        return body;
    }

    /** Returns the current authenticated identity — used by the frontend on load. */
    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal AuthPrincipal principal) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", principal.userId());
        body.put("tenantId", principal.tenantId());
        body.put("role", principal.role());
        return body;
    }

    private Map<String, Object> toResponse(AuthService.AuthResult r, String refreshToken) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("token", r.token());
        body.put("refreshToken", refreshToken);
        body.put("expiresInSeconds", r.expiresInSeconds());
        body.put("email", r.email());
        body.put("tenantId", r.tenantId());
        body.put("role", r.role());
        return body;
    }
}
