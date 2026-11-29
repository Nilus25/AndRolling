package com.imdbselector.application.usecase.auth;

import com.imdbselector.application.port.out.TokenClaims;
import com.imdbselector.application.port.out.TokenPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class AuthenticateTokenUseCase {
    private final TokenPort tokenPort;
    private final UserRepository userRepository;

    public AuthenticateTokenUseCase(TokenPort tokenPort, UserRepository userRepository) {
        this.tokenPort = Objects.requireNonNull(tokenPort);
        this.userRepository = Objects.requireNonNull(userRepository);
    }

    public UserId execute(String token) {
        if (token == null || token.isBlank()) {
            throw new UnauthorizedException("Authentication required");
        }
        TokenClaims claims = tokenPort.verifyToken(token)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired session"));
        Integer currentVersion = userRepository.findTokenVersionById(claims.userId())
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired session"));
        if (claims.tokenVersion() != currentVersion) {
            throw new UnauthorizedException("Invalid or expired session");
        }
        return claims.userId();
    }
}
