package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.user.ClearMediaProgressUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.StartMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UpdateQueryFlavorUseCase;
import com.imdbselector.application.usecase.user.UpdateUserPreferencesUseCase;
import com.imdbselector.application.usecase.user.UpdateUserSubscriptionsUseCase;
import com.imdbselector.application.usecase.user.UserExportData;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.infrastructure.adapter.in.http.dto.UserDtos;
import io.javalin.Javalin;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;

public final class UserController {
    private final GetUserDetailsUseCase getUserDetails;
    private final ExportUserDataUseCase exportUserData;
    private final UpdateQueryFlavorUseCase updateQueryFlavor;
    private final DeleteUserUseCase deleteUser;
    private final MarkMediaSeenUseCase markMediaSeen;
    private final UnmarkMediaSeenUseCase unmarkMediaSeen;
    private final StartMediaProgressUseCase startMediaProgress;
    private final ClearMediaProgressUseCase clearMediaProgress;
    private final UpdateUserPreferencesUseCase updateUserPreferences;
    private final UpdateUserSubscriptionsUseCase updateUserSubscriptions;
    private final AuthRequestContext authContext;
    private final Clock clock;

    public UserController(
            GetUserDetailsUseCase getUserDetails,
            ExportUserDataUseCase exportUserData,
            UpdateQueryFlavorUseCase updateQueryFlavor,
            DeleteUserUseCase deleteUser,
            MarkMediaSeenUseCase markMediaSeen,
            UnmarkMediaSeenUseCase unmarkMediaSeen,
            AuthRequestContext authContext,
            Clock clock
    ) {
        this(
                getUserDetails,
                exportUserData,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                null,
                null,
                authContext,
                clock
        );
    }

    public UserController(
            GetUserDetailsUseCase getUserDetails,
            ExportUserDataUseCase exportUserData,
            UpdateQueryFlavorUseCase updateQueryFlavor,
            DeleteUserUseCase deleteUser,
            MarkMediaSeenUseCase markMediaSeen,
            UnmarkMediaSeenUseCase unmarkMediaSeen,
            StartMediaProgressUseCase startMediaProgress,
            ClearMediaProgressUseCase clearMediaProgress,
            AuthRequestContext authContext,
            Clock clock
    ) {
        this(
                getUserDetails,
                exportUserData,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                startMediaProgress,
                clearMediaProgress,
                null,
                null,
                authContext,
                clock
        );
    }

    public UserController(
            GetUserDetailsUseCase getUserDetails,
            ExportUserDataUseCase exportUserData,
            UpdateQueryFlavorUseCase updateQueryFlavor,
            DeleteUserUseCase deleteUser,
            MarkMediaSeenUseCase markMediaSeen,
            UnmarkMediaSeenUseCase unmarkMediaSeen,
            StartMediaProgressUseCase startMediaProgress,
            ClearMediaProgressUseCase clearMediaProgress,
            UpdateUserPreferencesUseCase updateUserPreferences,
            UpdateUserSubscriptionsUseCase updateUserSubscriptions,
            AuthRequestContext authContext,
            Clock clock
    ) {
        this.getUserDetails = Objects.requireNonNull(getUserDetails);
        this.exportUserData = Objects.requireNonNull(exportUserData);
        this.updateQueryFlavor = Objects.requireNonNull(updateQueryFlavor);
        this.deleteUser = Objects.requireNonNull(deleteUser);
        this.markMediaSeen = Objects.requireNonNull(markMediaSeen);
        this.unmarkMediaSeen = Objects.requireNonNull(unmarkMediaSeen);
        this.startMediaProgress = startMediaProgress;
        this.clearMediaProgress = clearMediaProgress;
        this.updateUserPreferences = updateUserPreferences;
        this.updateUserSubscriptions = updateUserSubscriptions;
        this.authContext = Objects.requireNonNull(authContext);
        this.clock = Objects.requireNonNull(clock);
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/users/me", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ctx.json(UserDtos.UserDetailsResponse.from(getUserDetails.execute(userId)));
        });

        app.patch("/api/users/me/preferences", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            UserDtos.UpdatePreferencesRequest req = ctx.bodyAsClass(UserDtos.UpdatePreferencesRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be empty");
            }
            boolean hasFlavor = req.queryFlavor() != null && !req.queryFlavor().isBlank();
            boolean hasRegion = req.watchRegion() != null;
            if (!hasFlavor && !hasRegion) {
                throw new IllegalArgumentException("queryFlavor or watchRegion must be provided");
            }
            QueryFlavor flavor = hasFlavor ? QueryFlavor.fromString(req.queryFlavor()) : null;
            RegionCode region = null;
            if (hasRegion && !req.watchRegion().isBlank()) {
                region = RegionCode.of(req.watchRegion());
            }
            User updated;
            if (updateUserPreferences != null) {
                updated = updateUserPreferences.execute(userId, flavor, region, hasRegion);
            } else {
                if (!hasFlavor) {
                    throw new IllegalArgumentException("queryFlavor must not be blank");
                }
                updated = updateQueryFlavor.execute(userId, flavor);
            }
            ctx.json(UserDtos.UserResponse.from(updated));
        });

        app.put("/api/users/me/subscriptions", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            if (updateUserSubscriptions == null) {
                throw new IllegalStateException("UpdateUserSubscriptionsUseCase is not configured");
            }
            UserDtos.UpdateSubscriptionsRequest req = ctx.bodyAsClass(UserDtos.UpdateSubscriptionsRequest.class);
            java.util.List<UserDtos.SubscriptionDto> rawSubs = req == null || req.subscriptions() == null
                    ? java.util.List.of()
                    : req.subscriptions();
            if (rawSubs.size() > 100) {
                throw new IllegalArgumentException("At most 100 streaming subscriptions are allowed");
            }
            java.util.Set<com.imdbselector.domain.valueobject.UserSubscription> validSubs = new java.util.LinkedHashSet<>();
            for (UserDtos.SubscriptionDto dto : rawSubs) {
                if (dto == null || dto.providerId() <= 0 || dto.regionCode() == null || dto.regionCode().isBlank()) {
                    throw new IllegalArgumentException("Each subscription must specify a positive providerId and a valid regionCode");
                }
                validSubs.add(com.imdbselector.domain.valueobject.UserSubscription.of(dto.providerId(), dto.regionCode()));
            }
            User updated = updateUserSubscriptions.execute(userId, validSubs);
            ctx.json(UserDtos.UserResponse.from(updated));
        });

        app.get("/api/users/me/export", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            UserExportData exportData = exportUserData.execute(userId);
            String date = LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString();
            ctx.header("Content-Disposition", "attachment; filename=\"cinema-roulette-backup-" + date + ".json\"");
            ctx.header("Cache-Control", "no-store");
            ctx.json(UserDtos.UserExportResponse.from(exportData));
        });

        app.delete("/api/users/me", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            deleteUser.execute(userId);
            authContext.clearAuthCookie(ctx);
            ctx.status(204);
        });

        app.post("/api/users/me/seen/{mediaId}", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            User updated = markMediaSeen.execute(userId, mediaId);
            ctx.json(UserDtos.UserResponse.from(updated));
        });

        app.delete("/api/users/me/seen/{mediaId}", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            User updated = unmarkMediaSeen.execute(userId, mediaId);
            ctx.json(UserDtos.UserResponse.from(updated));
        });

        app.put("/api/users/me/progress/{mediaId}", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            if (startMediaProgress != null) {
                startMediaProgress.execute(userId, mediaId);
            }
            ctx.header("Cache-Control", "no-store");
            ctx.status(204);
        });

        app.delete("/api/users/me/progress/{mediaId}", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            if (clearMediaProgress != null) {
                clearMediaProgress.execute(userId, mediaId);
            }
            ctx.header("Cache-Control", "no-store");
            ctx.status(204);
        });
    }
}
