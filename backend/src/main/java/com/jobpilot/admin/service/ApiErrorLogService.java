package com.jobpilot.admin.service;

import com.jobpilot.auth.security.AuthUserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class ApiErrorLogService {

    private static final Logger logger = LoggerFactory.getLogger(ApiErrorLogService.class);

    private final JdbcTemplate jdbc;

    public ApiErrorLogService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(String method, String path, int statusCode) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication == null ? null : authentication.getPrincipal();
        Object userId = principal instanceof AuthUserPrincipal authUser ? authUser.userId() : null;
        String boundedPath = path.length() > 500 ? path.substring(0, 500) : path;
        try {
            jdbc.update("""
                    INSERT INTO api_error_logs (user_id, request_method, request_path, status_code)
                    VALUES (?, ?, ?, ?)
                    """, userId, method, boundedPath, statusCode);
        } catch (DataAccessException exception) {
            logger.error("Could not persist API error metric for {} {} (status {})",
                    method, boundedPath, statusCode, exception);
        }
    }
}
