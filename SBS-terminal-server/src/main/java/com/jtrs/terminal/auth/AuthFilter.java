package com.jtrs.terminal.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 简单 Bearer Token 校验：/api/** 除健康检查与登录外都需要 token。 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    private static final Set<String> PUBLIC_PATHS =
            Collections.unmodifiableSet(new HashSet<>(Arrays.asList("/api/health", "/api/auth/login")));
    private static final Set<String> CORS_ORIGINS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("http://localhost:5173", "http://127.0.0.1:5173")));

    private final AuthService authService;

    public AuthFilter(AuthService authService) {
        this.authService = authService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/") || PUBLIC_PATHS.contains(path)
                || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : null;
        if (!authService.isValid(token)) {
            writeUnauthorized(request, response);
            return;
        }
        request.setAttribute("token", token);
        chain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && CORS_ORIGINS.contains(origin)) {
            response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin);
            response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");
        }
        response.getOutputStream().write("{\"message\":\"未登录或登录已过期\"}".getBytes(StandardCharsets.UTF_8));
    }
}
