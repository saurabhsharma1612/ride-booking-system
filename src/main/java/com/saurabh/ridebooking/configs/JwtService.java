package com.saurabh.ridebooking.configs;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

@Service
public class JwtService {

    private static final String SESSION_ID = "sid";

    /** Who an access token belongs to, and the login it came from. */
    public record AccessToken(String email, UUID sessionId) {
    }

    private final SecretKey secretKey;
    private final Duration expiration;

    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.expiration}") Duration expiration
    ) {
        this.secretKey = Keys.hmacShaKeyFor(
                io.jsonwebtoken.io.Decoders.BASE64.decode(secret)
        );
        this.expiration = expiration;
    }

    public String generateAccessToken(String email, UUID sessionId) {

        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expiration.toMillis());

        return Jwts.builder()
                .subject(email)
                .claim(SESSION_ID, sessionId.toString())
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(secretKey)
                .compact();
    }

    /** Empty if the token is invalid, expired or doesn't name its login. */
    public Optional<AccessToken> readAccessToken(String token) {

        try {
            Claims claims = getClaims(token);

            return Optional.of(new AccessToken(
                    claims.getSubject(),
                    UUID.fromString(claims.get(SESSION_ID, String.class))
            ));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private Claims getClaims(String token) {

        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}