package org.myorganization.template.webapp.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Access to the user that issued the current request.
 */
public final class AuthenticatedUser {

    private AuthenticatedUser() {
    }

    /**
     * Returns the username of the authenticated user.
     *
     * @return the username, or {@code null} when the request is not authenticated
     */
    public static String username() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null ? authentication.getName() : null;
    }
}
