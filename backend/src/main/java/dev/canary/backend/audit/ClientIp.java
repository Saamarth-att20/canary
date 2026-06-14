package dev.canary.backend.audit;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Best-effort client IP extraction for audit records. Honors X-Forwarded-For
 * (first hop) when present, since the app typically runs behind a proxy/load
 * balancer; falls back to the socket remote address.
 *
 * @author Saamarth Attray
 */
public final class ClientIp {

    private ClientIp() {}

    public static String from(HttpServletRequest request) {
        if (request == null) return null;
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            int comma = xff.indexOf(',');
            return (comma > 0 ? xff.substring(0, comma) : xff).trim();
        }
        return request.getRemoteAddr();
    }
}
