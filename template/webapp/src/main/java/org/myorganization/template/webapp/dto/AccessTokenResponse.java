package org.myorganization.template.webapp.dto;

/**
 * Response body of the login and refresh endpoints.
 * <p>
 * Contains only the access token. The refresh token is never included in the body;
 * it is delivered through an HttpOnly cookie.
 *
 * @param accessToken the JWT access token
 */
public record AccessTokenResponse(String accessToken) {
}
