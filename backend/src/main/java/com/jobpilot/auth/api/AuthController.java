package com.jobpilot.auth.api;

import com.jobpilot.auth.dto.CsrfResponse;
import com.jobpilot.auth.dto.LoginRequest;
import com.jobpilot.auth.dto.RegisterRequest;
import com.jobpilot.auth.dto.UserResponse;
import com.jobpilot.auth.security.AuthCookieService;
import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.auth.service.AuthService;
import com.jobpilot.common.error.AuthenticationFailedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService cookieService;

    public AuthController(AuthService authService, AuthCookieService cookieService) {
        this.authService = authService;
        this.cookieService = cookieService;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken csrfToken) {
        return new CsrfResponse(csrfToken.getHeaderName(), csrfToken.getToken());
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        AuthService.AuthSessionResult result = authService.register(
                request,
                servletRequest.getHeader(HttpHeaders.USER_AGENT),
                servletRequest.getRemoteAddr()
        );
        cookieService.writeAuthCookies(servletResponse, result.accessToken(), result.refreshToken());
        return ResponseEntity.status(HttpStatus.CREATED).body(result.user());
    }

    @PostMapping("/login")
    public UserResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        AuthService.AuthSessionResult result = authService.login(
                request,
                servletRequest.getHeader(HttpHeaders.USER_AGENT),
                servletRequest.getRemoteAddr()
        );
        cookieService.writeAuthCookies(servletResponse, result.accessToken(), result.refreshToken());
        return result.user();
    }

    @PostMapping("/refresh")
    public UserResponse refresh(
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        String rawRefreshToken = cookieService.readRefreshToken(servletRequest)
                .orElseThrow(() -> {
                    cookieService.clearAuthCookies(servletResponse);
                    return new AuthenticationFailedException("No active session found.");
                });
        try {
            AuthService.AuthSessionResult result = authService.refresh(
                    rawRefreshToken,
                    servletRequest.getHeader(HttpHeaders.USER_AGENT),
                    servletRequest.getRemoteAddr()
            );
            cookieService.writeAuthCookies(servletResponse, result.accessToken(), result.refreshToken());
            return result.user();
        } catch (AuthenticationFailedException ex) {
            cookieService.clearAuthCookies(servletResponse);
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        Optional<String> refreshToken = cookieService.readRefreshToken(servletRequest);
        authService.logout(refreshToken);
        cookieService.clearAuthCookies(servletResponse);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthUserPrincipal principal) {
        if (principal == null) {
            throw new AuthenticationFailedException("Authentication is required.");
        }
        return authService.getCurrentUser(principal.userId());
    }
}
