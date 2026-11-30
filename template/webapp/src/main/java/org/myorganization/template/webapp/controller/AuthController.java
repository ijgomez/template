package org.myorganization.template.webapp.controller;

import org.myorganization.template.domain.dto.LoginRequest;
import org.myorganization.template.webapp.dto.AccessTokenResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * REST controller for authentication operations.
 * <p>
 * Exposes endpoints for login, token refresh and logout.
 * The refresh token is delivered and read via an HttpOnly cookie —
 * it is never exposed to client-side JavaScript.
 * All endpoints are publicly accessible (configured in SecurityConfig).
 */
@RequestMapping("/api/v1/auth")
public interface AuthController {

    /**
     * Authenticates a user and returns the access token in the response body.
     * The refresh token is set as an HttpOnly cookie.
     *
     * @param loginRequest the login credentials
     * @return 200 OK with access token in body; refresh token in Set-Cookie header
     */
    @PostMapping("/login")
    ResponseEntity<AccessTokenResponse> login(@Valid @RequestBody LoginRequest loginRequest);

    /**
     * Refreshes the token pair using the refresh token from the HttpOnly cookie.
     * Returns a new access token in the body and a rotated refresh token cookie.
     *
     * @param request the HTTP request containing the cookie
     * @return 200 OK with new access token; rotated refresh token in Set-Cookie header
     */
    @PostMapping("/refresh")
    ResponseEntity<AccessTokenResponse> refresh(HttpServletRequest request);

    /**
     * Invalidates the refresh token and clears the cookie (logout).
     *
     * @param request the HTTP request containing the cookie
     * @return 200 OK with cleared cookie
     */
    @PostMapping("/logout")
    ResponseEntity<Void> logout(HttpServletRequest request);

}
