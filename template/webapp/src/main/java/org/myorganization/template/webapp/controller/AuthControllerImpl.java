package org.myorganization.template.webapp.controller;

import org.myorganization.template.core.service.AuthService;
import org.myorganization.template.domain.dto.LoginRequest;
import org.myorganization.template.domain.dto.TokenResponse;
import org.myorganization.template.webapp.dto.AccessTokenResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * REST controller implementation of {@link AuthController}.
 */
@RestController
public class AuthControllerImpl implements AuthController {

    private final AuthService authService;
    private final String cookieName;
    private final String cookiePath;
    private final long cookieMaxAge;
    private final boolean cookieSecure;
    private final String cookieSameSite;

    public AuthControllerImpl(AuthService authService,
            @Value("${template.auth.cookie.name:refresh-token}") String cookieName,
            @Value("${template.auth.cookie.path:/template/api/v1/auth}") String cookiePath,
            @Value("${template.auth.cookie.max-age-seconds:604800}") long cookieMaxAge,
            @Value("${template.auth.cookie.secure:true}") boolean cookieSecure,
            @Value("${template.auth.cookie.same-site:Strict}") String cookieSameSite) {
        this.authService = authService;
        this.cookieName = cookieName;
        this.cookiePath = cookiePath;
        this.cookieMaxAge = cookieMaxAge;
        this.cookieSecure = cookieSecure;
        this.cookieSameSite = cookieSameSite;
    }


    @Override
    public ResponseEntity<AccessTokenResponse> login(LoginRequest loginRequest) {
        TokenResponse tokenResponse = authService.authenticate(loginRequest);

        ResponseCookie cookie = buildRefreshTokenCookie(tokenResponse.refreshToken(), cookieMaxAge);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(new AccessTokenResponse(tokenResponse.accessToken()));
    }

    @Override
    public ResponseEntity<AccessTokenResponse> refresh(HttpServletRequest request) {
        String refreshToken = extractRefreshTokenFromCookie(request);

        if (refreshToken == null || refreshToken.isBlank()) {
            return ResponseEntity.status(401).build();
        }

        TokenResponse tokenResponse = authService.refreshToken(refreshToken);

        ResponseCookie cookie = buildRefreshTokenCookie(tokenResponse.refreshToken(), cookieMaxAge);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(new AccessTokenResponse(tokenResponse.accessToken()));
    }

    @Override
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        String refreshToken = extractRefreshTokenFromCookie(request);

        if (refreshToken != null && !refreshToken.isBlank()) {
            authService.logout(refreshToken);
        }

        // Clear the cookie by setting maxAge to 0
        ResponseCookie clearCookie = buildRefreshTokenCookie("", 0);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .build();
    }

    /**
     * Extracts the refresh token value from the request cookies.
     */
    private String extractRefreshTokenFromCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /**
     * Builds the refresh token cookie with the configured security attributes.
     */
    private ResponseCookie buildRefreshTokenCookie(String value, long maxAge) {
        return ResponseCookie.from(cookieName, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .path(cookiePath)
                .maxAge(maxAge)
                .sameSite(cookieSameSite)
                .build();
    }
}
