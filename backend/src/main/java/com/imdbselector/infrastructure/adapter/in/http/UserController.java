package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.user.AccountImportReport;
import com.imdbselector.application.usecase.user.ClearMediaProgressUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.ImdbRatingsImportReport;
import com.imdbselector.application.usecase.user.ImportImdbRatingsUseCase;
import com.imdbselector.application.usecase.user.ImportLetterboxdArchiveUseCase;
import com.imdbselector.application.usecase.user.ImportUserDataUseCase;
import com.imdbselector.application.usecase.user.LetterboxdImportJobStatus;
import com.imdbselector.application.usecase.user.LetterboxdImportOptions;
import com.imdbselector.application.usecase.user.LetterboxdImportPreview;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.StartMediaProgressUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UpdateQueryFlavorUseCase;
import com.imdbselector.application.usecase.user.UpdateUserPreferencesUseCase;
import com.imdbselector.application.usecase.user.UpdateUserSubscriptionsUseCase;
import com.imdbselector.application.usecase.user.UserBackupDocument;
import com.imdbselector.application.usecase.user.UserExportData;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.QueryFlavor;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.infrastructure.adapter.in.http.dto.UserDtos;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class UserController {
    private static final long DEFAULT_MAX_BACKUP_UPLOAD_BYTES = 10L * 1024 * 1024;
    public static final long DEFAULT_MAX_LETTERBOXD_ZIP_BYTES = 15L * 1024 * 1024;

    private final GetUserDetailsUseCase getUserDetails;
    private final ExportUserDataUseCase exportUserData;
    private final ImportUserDataUseCase importUserData;
    private final ImportImdbRatingsUseCase importImdbRatings;
    private final ImportLetterboxdArchiveUseCase importLetterboxdArchive;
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
    private final long maxBackupUploadBytes;
    private final long maxLetterboxdZipBytes;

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
                null,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                null,
                null,
                null,
                null,
                authContext,
                clock,
                DEFAULT_MAX_BACKUP_UPLOAD_BYTES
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
                null,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                startMediaProgress,
                clearMediaProgress,
                null,
                null,
                authContext,
                clock,
                DEFAULT_MAX_BACKUP_UPLOAD_BYTES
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
        this(
                getUserDetails,
                exportUserData,
                null,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                startMediaProgress,
                clearMediaProgress,
                updateUserPreferences,
                updateUserSubscriptions,
                authContext,
                clock,
                DEFAULT_MAX_BACKUP_UPLOAD_BYTES
        );
    }

    public UserController(
            GetUserDetailsUseCase getUserDetails,
            ExportUserDataUseCase exportUserData,
            ImportUserDataUseCase importUserData,
            UpdateQueryFlavorUseCase updateQueryFlavor,
            DeleteUserUseCase deleteUser,
            MarkMediaSeenUseCase markMediaSeen,
            UnmarkMediaSeenUseCase unmarkMediaSeen,
            StartMediaProgressUseCase startMediaProgress,
            ClearMediaProgressUseCase clearMediaProgress,
            UpdateUserPreferencesUseCase updateUserPreferences,
            UpdateUserSubscriptionsUseCase updateUserSubscriptions,
            AuthRequestContext authContext,
            Clock clock,
            long maxBackupUploadBytes
    ) {
        this(
                getUserDetails,
                exportUserData,
                importUserData,
                null,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                startMediaProgress,
                clearMediaProgress,
                updateUserPreferences,
                updateUserSubscriptions,
                authContext,
                clock,
                maxBackupUploadBytes
        );
    }

    public UserController(
            GetUserDetailsUseCase getUserDetails,
            ExportUserDataUseCase exportUserData,
            ImportUserDataUseCase importUserData,
            ImportImdbRatingsUseCase importImdbRatings,
            UpdateQueryFlavorUseCase updateQueryFlavor,
            DeleteUserUseCase deleteUser,
            MarkMediaSeenUseCase markMediaSeen,
            UnmarkMediaSeenUseCase unmarkMediaSeen,
            StartMediaProgressUseCase startMediaProgress,
            ClearMediaProgressUseCase clearMediaProgress,
            UpdateUserPreferencesUseCase updateUserPreferences,
            UpdateUserSubscriptionsUseCase updateUserSubscriptions,
            AuthRequestContext authContext,
            Clock clock,
            long maxBackupUploadBytes
    ) {
        this(
                getUserDetails,
                exportUserData,
                importUserData,
                importImdbRatings,
                null,
                updateQueryFlavor,
                deleteUser,
                markMediaSeen,
                unmarkMediaSeen,
                startMediaProgress,
                clearMediaProgress,
                updateUserPreferences,
                updateUserSubscriptions,
                authContext,
                clock,
                maxBackupUploadBytes,
                DEFAULT_MAX_LETTERBOXD_ZIP_BYTES
        );
    }

    public UserController(
            GetUserDetailsUseCase getUserDetails,
            ExportUserDataUseCase exportUserData,
            ImportUserDataUseCase importUserData,
            ImportImdbRatingsUseCase importImdbRatings,
            ImportLetterboxdArchiveUseCase importLetterboxdArchive,
            UpdateQueryFlavorUseCase updateQueryFlavor,
            DeleteUserUseCase deleteUser,
            MarkMediaSeenUseCase markMediaSeen,
            UnmarkMediaSeenUseCase unmarkMediaSeen,
            StartMediaProgressUseCase startMediaProgress,
            ClearMediaProgressUseCase clearMediaProgress,
            UpdateUserPreferencesUseCase updateUserPreferences,
            UpdateUserSubscriptionsUseCase updateUserSubscriptions,
            AuthRequestContext authContext,
            Clock clock,
            long maxBackupUploadBytes,
            long maxLetterboxdZipBytes
    ) {
        this.getUserDetails = Objects.requireNonNull(getUserDetails);
        this.exportUserData = Objects.requireNonNull(exportUserData);
        this.importUserData = importUserData;
        this.importImdbRatings = importImdbRatings;
        this.importLetterboxdArchive = importLetterboxdArchive;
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
        this.maxBackupUploadBytes = maxBackupUploadBytes > 0 ? maxBackupUploadBytes : DEFAULT_MAX_BACKUP_UPLOAD_BYTES;
        this.maxLetterboxdZipBytes = maxLetterboxdZipBytes > 0 ? maxLetterboxdZipBytes : DEFAULT_MAX_LETTERBOXD_ZIP_BYTES;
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
            List<UserDtos.SubscriptionDto> rawSubs = req == null || req.subscriptions() == null
                    ? List.of()
                    : req.subscriptions();
            if (rawSubs.size() > 100) {
                throw new IllegalArgumentException("At most 100 streaming subscriptions are allowed");
            }
            Set<UserSubscription> validSubs = new LinkedHashSet<>();
            for (UserDtos.SubscriptionDto dto : rawSubs) {
                if (dto == null || dto.providerId() <= 0 || dto.regionCode() == null || dto.regionCode().isBlank()) {
                    throw new IllegalArgumentException("Each subscription must specify a positive providerId and a valid regionCode");
                }
                validSubs.add(UserSubscription.of(dto.providerId(), dto.regionCode()));
            }
            User updated = updateUserSubscriptions.execute(userId, validSubs);
            ctx.json(UserDtos.UserResponse.from(updated));
        });

        app.get("/api/users/me/export", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            UserExportData exportData = exportUserData.execute(userId);
            String date = LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString();
            ctx.header("Content-Disposition", "attachment; filename=\"androlling-backup-" + date + ".json\"");
            ctx.header("Cache-Control", "no-store");
            ctx.json(UserDtos.UserExportResponse.from(exportData));
        });

        if (importUserData != null) {
            app.post("/api/users/me/import/preview", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                UserBackupDocument doc = parseBackupDocument(ctx);
                boolean overwriteConflicts = parseOverwriteConflicts(ctx);
                AccountImportReport report = importUserData.preview(userId, doc, overwriteConflicts);
                ctx.json(UserDtos.AccountImportReportResponse.from(report));
            });

            app.post("/api/users/me/import", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                UserBackupDocument doc = parseBackupDocument(ctx);
                boolean overwriteConflicts = parseOverwriteConflicts(ctx);
                AccountImportReport report = importUserData.execute(userId, doc, overwriteConflicts);
                ctx.json(UserDtos.AccountImportReportResponse.from(report));
            });
        }

        if (importImdbRatings != null) {
            app.post("/api/users/me/import/imdb-ratings/preview", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                UploadedFile file = requireBoundedCsv(ctx);
                boolean overwriteConflicts = parseOverwriteConflicts(ctx);
                try (InputStream is = file.content()) {
                    ImdbRatingsImportReport report = importImdbRatings.preview(userId, is, overwriteConflicts);
                    ctx.json(UserDtos.ImdbRatingsImportReportResponse.from(report));
                }
            });

            app.post("/api/users/me/import/imdb-ratings", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                UploadedFile file = requireBoundedCsv(ctx);
                boolean overwriteConflicts = parseOverwriteConflicts(ctx);
                try (InputStream is = file.content()) {
                    ImdbRatingsImportReport report = importImdbRatings.execute(userId, is, overwriteConflicts);
                    ctx.json(UserDtos.ImdbRatingsImportReportResponse.from(report));
                }
            });
        }

        if (importLetterboxdArchive != null) {
            app.post("/api/users/me/import/letterboxd/preview", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                UploadedFile file = requireBoundedZip(ctx);
                LetterboxdImportOptions options = parseLetterboxdOptions(ctx);
                try (InputStream is = file.content()) {
                    LetterboxdImportPreview preview = importLetterboxdArchive.preview(userId, is, options);
                    ctx.json(UserDtos.LetterboxdImportPreviewResponse.from(preview));
                }
            });

            app.post("/api/users/me/import/letterboxd", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                UploadedFile file = requireBoundedZip(ctx);
                LetterboxdImportOptions options = parseLetterboxdOptions(ctx);
                byte[] zipBytes = readBoundedBytes(file, maxLetterboxdZipBytes, "Letterboxd ZIP file exceeds maximum allowed size");
                LetterboxdImportJobStatus status = importLetterboxdArchive.startImport(userId, zipBytes, options);
                ctx.status(202).json(UserDtos.LetterboxdImportJobStatusResponse.from(status));
            });

            app.get("/api/users/me/import/letterboxd/jobs/active", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                java.util.Optional<LetterboxdImportJobStatus> active = importLetterboxdArchive.getActiveJob(userId);
                if (active.isEmpty()) {
                    ctx.status(204);
                    return;
                }
                ctx.json(UserDtos.LetterboxdImportJobStatusResponse.from(active.get()));
            });

            app.get("/api/users/me/import/letterboxd/jobs/{jobId}", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                UUID jobId = parseJobUuid(ctx.pathParam("jobId"));
                LetterboxdImportJobStatus status = importLetterboxdArchive.getJobStatus(userId, jobId)
                        .orElseThrow(() -> new ResourceNotFoundException("Letterboxd import job not found"));
                ctx.json(UserDtos.LetterboxdImportJobStatusResponse.from(status));
            });
        }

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

    private UserBackupDocument parseBackupDocument(Context ctx) {
        UploadedFile file = ctx.uploadedFile("file");
        if (file != null) {
            if (file.size() > maxBackupUploadBytes) {
                throw new IllegalArgumentException("Backup file exceeds maximum allowed size");
            }
            try (InputStream is = file.content()) {
                byte[] bytes = is.readNBytes((int) Math.min(maxBackupUploadBytes + 1, Integer.MAX_VALUE));
                if (bytes.length > maxBackupUploadBytes) {
                    throw new IllegalArgumentException("Backup file exceeds maximum allowed size");
                }
                String json = new String(bytes, StandardCharsets.UTF_8);
                UserDtos.UserBackupImportPayload payload = ctx.jsonMapper().fromJsonString(
                        json, UserDtos.UserBackupImportPayload.class);
                if (payload == null) {
                    throw new IllegalArgumentException("Backup file must not be empty");
                }
                return payload.toDocument();
            } catch (IOException ex) {
                throw new IllegalArgumentException("Failed to read uploaded backup file", ex);
            }
        }

        byte[] rawBody = ctx.bodyAsBytes();
        if (rawBody.length > maxBackupUploadBytes) {
            throw new IllegalArgumentException("Backup payload exceeds maximum allowed size");
        }
        UserDtos.UserBackupImportPayload payload = ctx.bodyAsClass(UserDtos.UserBackupImportPayload.class);
        if (payload == null) {
            throw new IllegalArgumentException("Request body must not be empty");
        }
        return payload.toDocument();
    }

    private UploadedFile requireBoundedCsv(Context ctx) {
        UploadedFile file = ctx.uploadedFile("file");
        if (file == null) {
            throw new IllegalArgumentException("Missing CSV file part 'file'");
        }
        if (file.size() > maxBackupUploadBytes) {
            throw new IllegalArgumentException("CSV file exceeds maximum allowed size");
        }
        return file;
    }

    private UploadedFile requireBoundedZip(Context ctx) {
        UploadedFile file = ctx.uploadedFile("file");
        if (file == null) {
            throw new IllegalArgumentException("Missing Letterboxd ZIP file part 'file'");
        }
        if (file.size() > maxLetterboxdZipBytes) {
            throw new IllegalArgumentException("Letterboxd ZIP file exceeds maximum allowed size");
        }
        return file;
    }

    private static byte[] readBoundedBytes(UploadedFile file, long maxBytes, String overflowMessage) {
        try (InputStream is = file.content()) {
            byte[] bytes = is.readNBytes((int) Math.min(maxBytes + 1L, Integer.MAX_VALUE));
            if (bytes.length > maxBytes) {
                throw new IllegalArgumentException(overflowMessage);
            }
            return bytes;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to read uploaded file", ex);
        }
    }

    private static LetterboxdImportOptions parseLetterboxdOptions(Context ctx) {
        String rawOptions = ctx.formParam("options");
        if (rawOptions == null || rawOptions.isBlank()) {
            return LetterboxdImportOptions.defaults();
        }
        UserDtos.LetterboxdImportOptionsRequest payload = ctx.jsonMapper().fromJsonString(
                rawOptions, UserDtos.LetterboxdImportOptionsRequest.class);
        return payload == null ? LetterboxdImportOptions.defaults() : payload.toDomainOptions();
    }

    private static UUID parseJobUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid job ID");
        }
    }

    private static boolean parseOverwriteConflicts(Context ctx) {
        String formValue = ctx.formParam("overwriteConflicts");
        if (formValue != null && !formValue.isBlank()) {
            return Boolean.parseBoolean(formValue.trim());
        }
        String queryValue = ctx.queryParam("overwriteConflicts");
        return queryValue != null && Boolean.parseBoolean(queryValue.trim());
    }
}
