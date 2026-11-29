package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.auth.AuthSession;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.adapter.in.http.dto.AuthDtos;
import com.imdbselector.infrastructure.adapter.in.http.dto.UserDtos;
import io.javalin.Javalin;

import java.util.Objects;

public final class AuthController {
    private final RegisterUserUseCase registerUser;
    private final LoginUserUseCase loginUser;
    private final LogoutUserUseCase logoutUser;
    private final ChangePasswordUseCase changePassword;
    private final GetUserDetailsUseCase getUserDetails;
    private final AuthRequestContext authContext;

    public AuthController(
            RegisterUserUseCase registerUser,
            LoginUserUseCase loginUser,
            LogoutUserUseCase logoutUser,
            ChangePasswordUseCase changePassword,
            GetUserDetailsUseCase getUserDetails,
            AuthRequestContext authContext
    ) {
        this.registerUser = Objects.requireNonNull(registerUser);
        this.loginUser = Objects.requireNonNull(loginUser);
        this.logoutUser = Objects.requireNonNull(logoutUser);
        this.changePassword = Objects.requireNonNull(changePassword);
        this.getUserDetails = Objects.requireNonNull(getUserDetails);
        this.authContext = Objects.requireNonNull(authContext);
    }

    public void registerRoutes(Javalin app) {
        app.post("/api/auth/register", ctx -> {
            AuthDtos.AuthRequest req = ctx.bodyAsClass(AuthDtos.AuthRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            AuthSession session = registerUser.execute(req.username(), req.password());
            authContext.setAuthCookie(ctx, session.token());
            ctx.status(201).json(UserDtos.UserDetailsResponse.from(getUserDetails.execute(session.user().id())));
        });

        app.post("/api/auth/login", ctx -> {
            AuthDtos.AuthRequest req = ctx.bodyAsClass(AuthDtos.AuthRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            AuthSession session = loginUser.execute(req.username(), req.password());
            authContext.setAuthCookie(ctx, session.token());
            ctx.json(UserDtos.UserDetailsResponse.from(getUserDetails.execute(session.user().id())));
        });

        app.post("/api/auth/logout", ctx -> {
            authContext.tryAuthenticatedUser(ctx).ifPresent(logoutUser::execute);
            authContext.clearAuthCookie(ctx);
            ctx.status(204);
        });

        app.get("/api/auth/me", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ctx.json(UserDtos.UserDetailsResponse.from(getUserDetails.execute(userId)));
        });

        app.post("/api/auth/password", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            AuthDtos.ChangePasswordRequest req = ctx.bodyAsClass(AuthDtos.ChangePasswordRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            AuthSession session = changePassword.execute(userId, req.currentPassword(), req.newPassword());
            authContext.setAuthCookie(ctx, session.token());
            ctx.status(204);
        });
    }
}
