package com.example.monitoring.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Trap 取込 API を Secret の Bearer Token で認証する。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TrapApiTokenFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(TrapApiTokenFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private final byte[] expectedToken;

    public TrapApiTokenFilter(@Value("${app.security.trap-api-token}") String expectedToken) {
        if (expectedToken == null || expectedToken.length() < 16) {
            throw new IllegalArgumentException("Trap API Token は16文字以上必要です");
        }
        this.expectedToken = expectedToken.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/traps");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        String suppliedToken = authorization != null && authorization.startsWith(BEARER_PREFIX)
                ? authorization.substring(BEARER_PREFIX.length()) : "";
        if (!MessageDigest.isEqual(expectedToken, suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            log.warn("Trap API の認証失敗: remoteAddress={}", request.getRemoteAddr());
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"認証に失敗しました\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
