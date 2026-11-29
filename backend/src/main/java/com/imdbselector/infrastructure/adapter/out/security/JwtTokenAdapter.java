package com.imdbselector.infrastructure.adapter.out.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.Claim;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.imdbselector.application.port.out.TokenClaims;
import com.imdbselector.application.port.out.TokenPort;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public final class JwtTokenAdapter implements TokenPort {
    private static final String ISSUER = "cinema-roulette";
    private static final String VERSION_CLAIM = "ver";

    private final Algorithm algorithm;
    private final JWTVerifier verifier;
    private final Clock clock;
    private final Duration ttl;

    public JwtTokenAdapter(String secret, Clock clock, Duration ttl) {
        if (secret == null || secret.length() < 16) {
            throw new IllegalArgumentException("JWT secret must be at least 16 characters");
        }
        this.clock = Objects.requireNonNull(clock);
        this.ttl = Objects.requireNonNull(ttl);
        this.algorithm = Algorithm.HMAC256(secret);
        JWTVerifier.BaseVerification verification = (JWTVerifier.BaseVerification) JWT.require(algorithm)
                .withIssuer(ISSUER);
        this.verifier = verification.build(this.clock);
    }

    @Override
    public String issueToken(UserId userId, String username, int tokenVersion) {
        Instant now = clock.instant();
        return JWT.create()
                .withIssuer(ISSUER)
                .withSubject(userId.value().toString())
                .withClaim("username", username)
                .withClaim(VERSION_CLAIM, tokenVersion)
                .withIssuedAt(now)
                .withExpiresAt(now.plus(ttl))
                .sign(algorithm);
    }

    @Override
    public Optional<TokenClaims> verifyToken(String token) {
        try {
            DecodedJWT decoded = verifier.verify(token);
            Claim versionClaim = decoded.getClaim(VERSION_CLAIM);
            Integer version = versionClaim == null ? null : versionClaim.asInt();
            if (version == null || version < 0) {
                return Optional.empty();
            }
            return Optional.of(new TokenClaims(UserId.fromString(decoded.getSubject()), version));
        } catch (JWTVerificationException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
