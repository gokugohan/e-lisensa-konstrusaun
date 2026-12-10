package tl.elisensa.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rate limit for the endpoints anyone can call without logging in (ADR 0034, OWASP API4: unrestricted resource
 * consumption): at most N requests per minute per client address on /api/public/**, then 429 with Retry-After.
 * Login itself is protected by Keycloak's brute-force detection. In memory, per API instance; behind a load balancer
 * the gateway should enforce the same limit, and the real client address must come from a trusted proxy
 * (server.forward-headers-strategy).
 */
@Component
public class PublicRateLimit extends OncePerRequestFilter {

    private final int perMinute;
    private final ConcurrentHashMap<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private volatile long window = currentMinute();

    public PublicRateLimit(@Value("${elisensa.rate-limit.public-per-minute:120}") int perMinute) {
        this.perMinute = perMinute;
    }

    private static long currentMinute() {
        return System.currentTimeMillis() / 60_000;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/public/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = currentMinute();
        if (now != window) { // a new minute: start counting again (also keeps the map small)
            synchronized (this) {
                if (now != window) { counts.clear(); window = now; }
            }
        }
        int n = counts.computeIfAbsent(request.getRemoteAddr(), k -> new AtomicInteger()).incrementAndGet();
        if (n > perMinute) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"status\":429,\"detail\":\"err.tooManyRequests\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
