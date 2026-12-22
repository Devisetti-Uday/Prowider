package com.prowider.config;

import com.prowider.service.HmacSignatureService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Protects all testing, admin simulation, retry, toggle, and payment-audit endpoints
 * with constant-time validation of the X-Admin-Key header against ADMIN_TEST_KEY.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class AdminKeyFilter extends OncePerRequestFilter {

    public static final String ADMIN_KEY_HEADER = "X-Admin-Key";

    private static final List<String> PROTECTED_PREFIXES = List.of(
            "/api/test/",
            "/api/payments/events",
            "/api/leads/pending",
            "/api/notifications/"
    );

    private final HmacSignatureService signatureService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        boolean requiresAdminKey = PROTECTED_PREFIXES.stream().anyMatch(path::startsWith)
                || (path.startsWith("/api/providers/") && path.endsWith("/toggle-active"));

        if (!requiresAdminKey) {
            filterChain.doFilter(request, response);
            return;
        }

        String providedKey = request.getHeader(ADMIN_KEY_HEADER);
        if (!signatureService.verifyAdminKey(providedKey)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            // Echo CORS origin when allowed so the browser can read the 401 JSON cleanly
            String origin = request.getHeader("Origin");
            if (origin != null && !origin.isBlank()) {
                response.setHeader("Access-Control-Allow-Origin", origin);
                response.setHeader("Access-Control-Allow-Headers", "*");
            }
            response.getWriter().write("""
                    {"status":401,"error":"UNAUTHORIZED","message":"Valid X-Admin-Key header is required for admin/test endpoints."}
                    """.trim());
            return;
        }

        filterChain.doFilter(request, response);
    }
}
