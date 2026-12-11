package org.myorganization.template.webapp.security;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link JwtTokenProvider}.
 */
class JwtTokenProviderTest {

    private static final String SECRET = "test-secret-key-that-is-at-least-32-characters-long";
    private static final String INSECURE_DEFAULT_SECRET =
            "default-secret-key-for-development-only-change-in-production-min-32-chars";
    private static final long ACCESS_TOKEN_EXPIRATION = 900_000L;

    private JwtTokenProvider jwtTokenProvider;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider(SECRET, ACCESS_TOKEN_EXPIRATION);
    }

    @Test
    void constructor_shouldFailFastWhenSecretIsBlank() {
        // SEC-03: sin JWT_SECRET el arranque debe fallar, no firmar con una clave vacía
        assertThatThrownBy(() -> new JwtTokenProvider("   ", ACCESS_TOKEN_EXPIRATION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("template.jwt.secret");
    }

    @Test
    void constructor_shouldFailFastWhenSecretIsTheRepositoryDefault() {
        // SEC-03: el secreto por defecto del repositorio es público y no debe ser utilizable
        assertThatThrownBy(() -> new JwtTokenProvider(INSECURE_DEFAULT_SECRET, ACCESS_TOKEN_EXPIRATION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("template.jwt.secret");
    }

    @Test
    void constructor_shouldFailFastWhenSecretIsShorterThan256Bits() {
        assertThatThrownBy(() -> new JwtTokenProvider("short-secret", ACCESS_TOKEN_EXPIRATION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("template.jwt.secret");
    }

    @Test
    void generateAccessToken_shouldReturnValidToken() {
        String token = jwtTokenProvider.generateAccessToken("admin", "Administrator", List.of("USER_READ", "USER_WRITE"));

        assertThat(token).isNotBlank();
        assertThat(jwtTokenProvider.validateToken(token)).isTrue();
    }

    @Test
    void generateAccessToken_shouldContainCorrectClaims() {
        List<String> actions = List.of("USER_READ", "PROFILE_READ", "DASHBOARD_READ");
        String token = jwtTokenProvider.generateAccessToken("testuser", "Operator", actions);

        assertThat(jwtTokenProvider.extractUsername(token)).isEqualTo("testuser");
        assertThat(jwtTokenProvider.extractProfile(token)).isEqualTo("Operator");
        assertThat(jwtTokenProvider.extractActions(token)).containsExactlyElementsOf(actions);
    }

    @Test
    void isRefreshToken_shouldReturnFalseForAccessToken() {
        String token = jwtTokenProvider.generateAccessToken("admin", "Admin", List.of("USER_READ"));

        assertThat(jwtTokenProvider.isRefreshToken(token)).isFalse();
    }

    @Test
    void isRefreshToken_shouldReturnFalseForOpaqueToken() {
        // Opaque tokens (UUIDs) are not valid JWTs, so isRefreshToken should return false
        assertThat(jwtTokenProvider.isRefreshToken("550e8400-e29b-41d4-a716-446655440000")).isFalse();
    }

    @Test
    void validateToken_shouldReturnFalseForInvalidToken() {
        assertThat(jwtTokenProvider.validateToken("invalid.token.here")).isFalse();
    }

    @Test
    void validateToken_shouldReturnFalseForTokenWithWrongSignature() {
        JwtTokenProvider otherProvider = new JwtTokenProvider(
                "another-secret-key-that-is-at-least-32-characters-long",
                ACCESS_TOKEN_EXPIRATION);

        String token = otherProvider.generateAccessToken("admin", "Admin", List.of("USER_READ"));

        assertThat(jwtTokenProvider.validateToken(token)).isFalse();
    }

    @Test
    void validateToken_shouldReturnFalseForExpiredToken() {
        JwtTokenProvider shortLivedProvider = new JwtTokenProvider(SECRET, 0L);

        String token = shortLivedProvider.generateAccessToken("admin", "Admin", List.of("USER_READ"));

        assertThat(jwtTokenProvider.validateToken(token)).isFalse();
    }

    @Test
    void validateToken_shouldReturnFalseForNullToken() {
        assertThat(jwtTokenProvider.validateToken(null)).isFalse();
    }

    @Test
    void validateToken_shouldReturnFalseForEmptyToken() {
        assertThat(jwtTokenProvider.validateToken("")).isFalse();
    }

    @Test
    void generateAccessToken_withEmptyActions_shouldWork() {
        String token = jwtTokenProvider.generateAccessToken("admin", "Admin", List.of());

        assertThat(jwtTokenProvider.validateToken(token)).isTrue();
        assertThat(jwtTokenProvider.extractActions(token)).isEmpty();
    }


    @Test
    void validateToken_shouldRejectTokenWithWrongIssuerOrAudience() {
        javax.crypto.SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String wrongIssuer = io.jsonwebtoken.Jwts.builder().issuer("other").audience().add("template-api").and()
                .subject("admin").expiration(new java.util.Date(System.currentTimeMillis() + 60000)).signWith(key).compact();
        String wrongAudience = io.jsonwebtoken.Jwts.builder().issuer("template").audience().add("other").and()
                .subject("admin").expiration(new java.util.Date(System.currentTimeMillis() + 60000)).signWith(key).compact();
        String noIssuerNoAudience = io.jsonwebtoken.Jwts.builder()
                .subject("admin").expiration(new java.util.Date(System.currentTimeMillis() + 60000)).signWith(key).compact();

        assertThat(jwtTokenProvider.validateToken(wrongIssuer)).isFalse();
        assertThat(jwtTokenProvider.validateToken(wrongAudience)).isFalse();
        assertThat(jwtTokenProvider.validateToken(noIssuerNoAudience)).isFalse();
    }

    @Test
    void validateToken_shouldRejectTokenSignedWithDifferentHmacAlgorithm() {
        javax.crypto.SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String hs384 = io.jsonwebtoken.Jwts.builder().issuer("template").audience().add("template-api").and()
                .subject("admin").expiration(new java.util.Date(System.currentTimeMillis() + 60000))
                .signWith(key, io.jsonwebtoken.Jwts.SIG.HS384).compact();

        assertThat(jwtTokenProvider.validateToken(hs384)).isFalse();
    }

    @Test
    void validateToken_shouldRejectUnsignedAlgNoneToken() {
        String unsigned = io.jsonwebtoken.Jwts.builder().issuer("template").audience().add("template-api").and()
                .subject("admin").expiration(new java.util.Date(System.currentTimeMillis() + 60000)).compact();

        assertThat(jwtTokenProvider.validateToken(unsigned)).isFalse();
    }
}
