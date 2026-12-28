package com.jobpilot.auth.security;

import com.jobpilot.admin.service.ApiErrorLogService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

public class ApiErrorLoggingFilter extends OncePerRequestFilter {

    private final ApiErrorLogService apiErrorLogService;

    public ApiErrorLoggingFilter(ApiErrorLogService apiErrorLogService) {
        this.apiErrorLogService = apiErrorLogService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } finally {
            int status = response.getStatus();
            if (status >= 400) {
                apiErrorLogService.record(request.getMethod(), request.getRequestURI(), status);
            }
        }
    }
}
