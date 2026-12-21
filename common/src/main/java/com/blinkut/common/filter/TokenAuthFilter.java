package com.blinkut.common.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

@Component
public class TokenAuthFilter extends OncePerRequestFilter {
    @Value("${AUTH_ENABLED:false}")
    private boolean authEnabled;

    private static final Set<String> PUBLIC_PATHS = Set.of(
        "/api/eval/setup",
        "/api/payments/webhook",
        "/actuator/health",
        "/actuator/prometheus",
        "/actuator/info"
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!authEnabled || PUBLIC_PATHS.contains(request.getRequestURI()) || request.getRequestURI().startsWith("/api/internal/")) {
            filterChain.doFilter(request, response);
            return;
        }
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer tok_")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Missing or invalid Bearer token\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
