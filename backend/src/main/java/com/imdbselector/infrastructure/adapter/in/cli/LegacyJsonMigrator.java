package com.imdbselector.infrastructure.adapter.in.cli;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.port.out.LegacyMigrationUserReader;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.PasswordHasherPort;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.infrastructure.adapter.out.persistence.DatabaseConfig;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqMediaItemRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqTransactionManager;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqUserRepository;
import com.imdbselector.infrastructure.adapter.out.persistence.JooqWatchlistRepository;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.zaxxer.hikari.HikariDataSource;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class LegacyJsonMigrator {
    private static final Logger log = LoggerFactory.getLogger(LegacyJsonMigrator.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static void main(String[] args) throws IOException {
        CliOptions options = CliOptions.parse(args);
        String jdbcUrl = System.getenv().getOrDefault("DB_URL", "jdbc:postgresql://localhost:5432/imdbselector");
        String dbUser = System.getenv().getOrDefault("DB_USER", "imdb");
        String dbPass = System.getenv().getOrDefault("DB_PASSWORD", "imdb");

        try (HikariDataSource ds = DatabaseConfig.createDataSource(jdbcUrl, dbUser, dbPass)) {
            DatabaseConfig.migrate(ds);
            JooqTransactionManager txManager = new JooqTransactionManager(ds);
            DSLContext dsl = DatabaseConfig.createDsl(txManager);
            Clock clock = Clock.systemUTC();
            JooqUserRepository userRepo = new JooqUserRepository(dsl, clock);
            LegacyJsonMigrator migrator = new LegacyJsonMigrator(
                    new JooqMediaItemRepository(dsl, clock),
                    new JooqWatchlistRepository(dsl),
                    userRepo,
                    userRepo,
                    new BcryptPasswordHasher(),
                    txManager,
                    clock
            );
            migrator.migrate(options.dataRoot(), options.ownerUsername(), options.defaultPassword());
        }
    }

    private final MediaItemRepository mediaRepo;
    private final WatchlistRepository watchlistRepo;
    private final UserRepository userRepo;
    private final LegacyMigrationUserReader userReader;
    private final PasswordHasherPort passwordHasher;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public LegacyJsonMigrator(
            MediaItemRepository mediaRepo,
            WatchlistRepository watchlistRepo,
            UserRepository userRepo,
            LegacyMigrationUserReader userReader,
            PasswordHasherPort passwordHasher,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.mediaRepo = Objects.requireNonNull(mediaRepo);
        this.watchlistRepo = Objects.requireNonNull(watchlistRepo);
        this.userRepo = Objects.requireNonNull(userRepo);
        this.userReader = Objects.requireNonNull(userReader);
        this.passwordHasher = Objects.requireNonNull(passwordHasher);
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public void migrate(Path dataRoot, String ownerUsername, String defaultPassword) throws IOException {
        Path userDir = dataRoot.resolve("user");
        if (Files.isDirectory(userDir)) {
            try (Stream<Path> files = Files.list(userDir)) {
                for (Path file : files.filter(p -> p.getFileName().toString().endsWith("_user.json")).toList()) {
                    importUserFile(file, defaultPassword);
                }
            }
        }

        Path watchlistDir = dataRoot.resolve("watchlist");
        if (Files.isDirectory(watchlistDir)) {
            User owner = resolveWatchlistOwner(ownerUsername);
            try (Stream<Path> files = Files.list(watchlistDir)) {
                for (Path file : files.filter(p -> p.getFileName().toString().endsWith("_watchlist.json")).toList()) {
                    importWatchlistFile(file, owner);
                }
            }
        }
    }

    private void importUserFile(Path file, String defaultPassword) throws IOException {
        LegacyUserJson raw = readJsonFile(file, LegacyUserJson.class);
        if (raw.name() == null || raw.name().isBlank()) {
            return;
        }
        String username = raw.name().trim();
        List<MediaItem> seenItems = toMediaItems(raw.seenMovies());
        List<MediaItem> allToResolve = new ArrayList<>(seenItems);
        MediaItem lastGenerated = toMediaItem(raw.lastMovieGenerated());
        if (lastGenerated != null) {
            allToResolve.add(lastGenerated);
        }

        transactionPort.inTransaction(() -> {
            List<MediaItem> resolved = resolveAndInsertMissing(mediaRepo, allToResolve);
            List<MediaItem> resolvedSeen = resolved.subList(0, seenItems.size());
            MediaItem resolvedLast = lastGenerated != null ? resolved.get(resolved.size() - 1) : null;

            Optional<User> existing = userRepo.findByName(username);
            User user = existing.orElseGet(() -> registerWithInitialPassword(username, defaultPassword));
            for (MediaItem seen : resolvedSeen) {
                user.markAsSeen(seen.id());
            }
            Instant now = clock.instant();
            if (resolvedLast != null) {
                user.recordGenerated(resolvedLast.id(), now);
            }
            userRepo.save(user);
            log.info("Migrated user '{}' ({} seen items)", user.name(), resolvedSeen.size());
        });
    }

    private User registerWithInitialPassword(String username, String defaultPassword) {
        if (defaultPassword == null || defaultPassword.length() < 8
                || defaultPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "Provide MIGRATE_DEFAULT_PASSWORD or --password (8-72 bytes) for migrated user: " + username);
        }
        return User.register(username, passwordHasher.hash(defaultPassword), clock.instant());
    }

    private User resolveWatchlistOwner(String ownerUsername) {
        if (ownerUsername != null && !ownerUsername.isBlank()) {
            return userRepo.findByName(ownerUsername.trim())
                    .orElseThrow(() -> new IllegalArgumentException("Watchlist owner user not found: " + ownerUsername));
        }
        List<User> allUsers = userReader.findAll();
        if (allUsers.size() == 1) {
            return allUsers.get(0);
        }
        throw new IllegalArgumentException(
                "Multiple or zero users in database; specify --owner <username> or MIGRATE_OWNER");
    }

    private void importWatchlistFile(Path file, User owner) throws IOException {
        LegacyWatchlistJson raw = readJsonFile(file, LegacyWatchlistJson.class);
        if (raw.name() == null || raw.name().isBlank()) {
            return;
        }
        String watchlistName = raw.name().trim();
        List<MediaItem> items = toMediaItems(raw.watchList());

        transactionPort.inTransaction(() -> {
            List<MediaItem> resolved = resolveAndInsertMissing(mediaRepo, items);
            List<MediaId> ids = resolved.stream().map(MediaItem::id).toList();
            Instant now = clock.instant();
            Watchlist watchlist = watchlistRepo.findByOwnerAndName(owner.id(), watchlistName)
                    .map(existing -> {
                        existing.replaceItems(ids, now);
                        return existing;
                    })
                    .orElseGet(() -> Watchlist.create(owner.id(), watchlistName, ids, now));
            watchlistRepo.save(watchlist);
            log.info("Migrated watchlist '{}' for owner '{}' ({} items)", watchlist.name(), owner.name(), ids.size());
        });
    }

    private static List<MediaItem> resolveAndInsertMissing(
            MediaItemRepository mediaItemRepository,
            List<MediaItem> parsedItems
    ) {
        if (parsedItems == null || parsedItems.isEmpty()) {
            return List.of();
        }
        List<ImdbId> imdbIds = parsedItems.stream()
                .map(MediaItem::imdbId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        java.util.Map<ImdbId, MediaItem> existingByImdbId = new java.util.LinkedHashMap<>();
        if (!imdbIds.isEmpty()) {
            for (MediaItem existing : mediaItemRepository.findByImdbIds(imdbIds)) {
                if (existing.imdbId() != null) {
                    existingByImdbId.putIfAbsent(existing.imdbId(), existing);
                }
            }
        }

        java.util.Map<ImdbId, MediaItem> newlyResolvedByImdbId = new java.util.LinkedHashMap<>();
        List<MediaItem> missing = new ArrayList<>();
        List<MediaItem> resolved = new ArrayList<>(parsedItems.size());

        for (MediaItem candidate : parsedItems) {
            ImdbId imdbId = candidate.imdbId();
            if (imdbId != null && existingByImdbId.containsKey(imdbId)) {
                resolved.add(existingByImdbId.get(imdbId));
            } else if (imdbId != null && newlyResolvedByImdbId.containsKey(imdbId)) {
                resolved.add(newlyResolvedByImdbId.get(imdbId));
            } else {
                if (imdbId != null) {
                    newlyResolvedByImdbId.put(imdbId, candidate);
                }
                missing.add(candidate);
                resolved.add(candidate);
            }
        }

        if (!missing.isEmpty()) {
            mediaItemRepository.insertMissing(missing);
        }
        return resolved;
    }

    private static <T> T readJsonFile(Path file, Class<T> type) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        CharsetDecoder utf8Decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        String content;
        try {
            content = utf8Decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (MalformedInputException e) {
            content = Charset.forName("windows-1252").decode(ByteBuffer.wrap(bytes)).toString();
        }
        return MAPPER.readValue(content, type);
    }

    private static List<MediaItem> toMediaItems(List<LegacyMovieJson> rawMovies) {
        if (rawMovies == null) {
            return List.of();
        }
        List<MediaItem> result = new ArrayList<>();
        for (LegacyMovieJson m : rawMovies) {
            MediaItem item = toMediaItem(m);
            if (item != null) {
                result.add(item);
            }
        }
        return result;
    }

    private static MediaItem toMediaItem(LegacyMovieJson m) {
        if (m == null || m.IMDBTag() == null || m.IMDBTag().isBlank() || m.title() == null || m.title().isBlank()) {
            return null;
        }
        Optional<MediaType> mediaTypeOpt = MediaType.tryFromLabel(m.type());
        if (mediaTypeOpt.isEmpty()) {
            return null;
        }
        ReleaseYear year = parseYear(m.year());
        Rating rating = parseRating(m.rating());
        Set<Genre> genres = m.genres() == null
                ? Set.of()
                : m.genres().stream()
                        .map(Genre::tryFromLabel)
                        .flatMap(Optional::stream)
                        .collect(Collectors.toSet());
        return MediaItem.builder(MediaId.random(), m.title(), mediaTypeOpt.get())
                .imdbId(new ImdbId(m.IMDBTag()))
                .director(m.director())
                .releaseYear(year)
                .imdbRating(rating)
                .imdbUrl(m.URL())
                .genres(genres)
                .source(MetadataSource.CSV)
                .build();
    }

    private static ReleaseYear parseYear(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new ReleaseYear(Integer.parseInt(raw.trim()));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Rating parseRating(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Rating.of(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private record CliOptions(Path dataRoot, String ownerUsername, String defaultPassword) {
        static CliOptions parse(String[] args) {
            String data = System.getenv().getOrDefault("MIGRATE_DATA_DIR", "data");
            String owner = System.getenv("MIGRATE_OWNER");
            String password = System.getenv("MIGRATE_DEFAULT_PASSWORD");

            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if ("--data".equals(arg) && i + 1 < args.length) {
                    data = args[++i];
                } else if ("--owner".equals(arg) && i + 1 < args.length) {
                    owner = args[++i];
                } else if ("--password".equals(arg) && i + 1 < args.length) {
                    password = args[++i];
                } else if (!arg.startsWith("--")) {
                    data = arg;
                }
            }
            return new CliOptions(Path.of(data), owner, password);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record LegacyUserJson(String name, List<LegacyMovieJson> seenMovies, LegacyMovieJson lastMovieGenerated) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record LegacyWatchlistJson(String name, List<LegacyMovieJson> watchList) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record LegacyMovieJson(String title, String IMDBTag, String URL, String director, String year, String rating, String type, List<String> genres) {
    }
}
