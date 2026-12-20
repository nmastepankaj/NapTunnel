package com.codingnap.naptunnel.server.api;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.Claim;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.codingnap.naptunnel.server.config.TunnelProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Verifies HS256 access tokens issued by CodingNap's Django SimpleJWT backend.
 */
@Component
public class JwtTokenVerifier {

    private final TunnelProperties properties;

    public JwtTokenVerifier(TunnelProperties properties) {
        this.properties = properties;
    }

    public record AuthenticatedUser(Long userId, String username, String name) {
    }

    public AuthenticatedUser verifyBearerHeader(String authorizationHeader) {
        String secret = properties.jwtSecret();
        if (secret == null || secret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "JWT authentication is not configured");
        }
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing Bearer JWT token");
        }
        String token = authorizationHeader.substring("Bearer ".length()).trim();
        if (token.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Empty Bearer JWT token");
        }

        try {
            JWTVerifier verifier = JWT.require(Algorithm.HMAC256(secret)).build();
            DecodedJWT jwt = verifier.verify(token);

            String tokenType = jwt.getClaim("token_type").asString();
            if (tokenType != null && !"access".equalsIgnoreCase(tokenType)) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Expected an access token");
            }

            Long userId = extractUserId(jwt.getClaim("user_id"));
            if (userId == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token missing user_id claim");
            }

            String username = jwt.getClaim("username").asString();
            String name = jwt.getClaim("name").asString();
            return new AuthenticatedUser(userId, username != null ? username : "user-" + userId, name != null ? name : "");
        } catch (JWTVerificationException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired JWT token");
        }
    }

    private Long extractUserId(Claim claim) {
        if (claim == null || claim.isMissing() || claim.isNull()) {
            return null;
        }
        Long asLong = claim.asLong();
        if (asLong != null) {
            return asLong;
        }
        String asStr = claim.asString();
        if (asStr != null) {
            try {
                return Long.parseLong(asStr);
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }
}
