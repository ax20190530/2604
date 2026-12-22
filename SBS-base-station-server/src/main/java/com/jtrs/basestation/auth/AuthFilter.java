package com.jtrs.basestation.auth;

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

/**
 * 鉴权过滤器：
 * 1) /api/station/** 为终端接入接口，校验请求头 X-Terminal-Account（终端账号）；
 * 2) 其余 /api/** 为基站操作台接口，校验 Bearer Token（登录返回）；
 * 3) /api/health、/api/auth/login、OPTIONS 预检放行。
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    public static final String TERMINAL_ACCOUNT_HEADER = "X-Terminal-Account";
    public static final String ATTR_TERMINAL_ACCOUNT = "terminalAccount";

    private static final Set<String> PUBLIC_PATHS =
            Collections.unmodifiableSet(new HashSet<>(Arrays.asList("/api/health", "/api/auth/login")));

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
        if (path.startsWith("/api/station/")) {
            String account = request.getHeader(TERMINAL_ACCOUNT_HEADER);
            if (account == null || account.trim().isEmpty()) {
                writeUnauthorized(request, response, "缺少终端标识（X-Terminal-Account）");
                return;
            }
            request.setAttribute(ATTR_TERMINAL_ACCOUNT, account.trim());
            chain.doFilter(request, response);
            return;
        }
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : null;
        if (!authService.isValid(token)) {
            writeUnauthorized(request, response, "未登录或登录已过期");
            return;
        }
        request.setAttribute("token", token);
        request.setAttribute("consoleAccount", authService.accountOf(token));
        chain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletRequest request, HttpServletResponse response, String message)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && (origin.startsWith("http://localhost:") || origin.startsWith("http://127.0.0.1:"))) {
            response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin);
            response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");
        }
        response.getOutputStream().write(("{\"message\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8));
    }
}
