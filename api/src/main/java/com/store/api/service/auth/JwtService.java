package com.store.api.service.auth;

import com.store.api.model.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;
import java.util.Set;

@Service
@Slf4j
public class JwtService {

    public static final int MCP_TOKEN_TTL_SECONDS = 900;
    private static final String MCP_SUMMARY_AUDIENCE = "fintrack-mcp-monthly-summary";
    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(
            @Value("${jwt.secret:}") String secret,
            @Value("${jwt.expiration-ms:604800000}") long expirationMs
    ) {
        if (secret == null || secret.isBlank() || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be configured with at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    public String generateToken(User user) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getId())
                .claim("fullName", user.getFullName())
                .claim("pictureUrl", user.getPictureUrl())
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(signingKey)
                .compact();
    }

    public String generateMcpSummaryToken(User user) {
        Date now = new Date();
        return Jwts.builder()
                .audience().add(MCP_SUMMARY_AUDIENCE).and()
                .claim("userId", user.getId())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + MCP_TOKEN_TTL_SECONDS * 1000L))
                .signWith(signingKey)
                .compact();
    }

    private Optional<Claims> validateAndGetClaims(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Optional.of(claims);
        } catch (Exception ex) {
            log.debug("Invalid JWT token rejected");
            return Optional.empty();
        }
    }

    public Optional<Long> extractUserId(String token) {
        return webClaims(token).map(JwtService::userId);
    }

    public Optional<Long> extractMcpSummaryUserId(String token) {
        return validateAndGetClaims(token)
                .filter(claims -> Set.of(MCP_SUMMARY_AUDIENCE).equals(claims.getAudience()))
                .filter(claims -> claims.getExpiration() != null)
                .map(JwtService::userId);
    }

    public Optional<String> extractEmail(String token) {
        return webClaims(token).map(Claims::getSubject);
    }

    private Optional<Claims> webClaims(String token) {
        return validateAndGetClaims(token)
                .filter(claims -> claims.getAudience() == null);
    }

    private static Long userId(Claims claims) {
        return claims.get("userId") instanceof Number id ? id.longValue() : null;
    }
}
