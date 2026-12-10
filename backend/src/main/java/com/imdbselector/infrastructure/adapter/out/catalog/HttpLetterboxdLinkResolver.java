package com.imdbselector.infrastructure.adapter.out.catalog;

import com.imdbselector.application.port.out.LetterboxdLinkResolverPort;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class HttpLetterboxdLinkResolver implements LetterboxdLinkResolverPort {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final int MAX_REDIRECTS = 3;
    private static final int MAX_BODY_BYTES = 256 * 1024;
    private static final Set<String> ALLOWED_HOSTS = Set.of("boxd.it", "letterboxd.com", "www.letterboxd.com");
    private static final Pattern TMDB_LINK_PATTERN = Pattern.compile(
            "themoviedb\\.org/(movie|tv)/(\\d+)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern IMDB_LINK_PATTERN = Pattern.compile(
            "imdb\\.com/title/(tt\\d{5,})",
            Pattern.CASE_INSENSITIVE
    );

    private final HttpClient httpClient;
    private final Function<String, List<InetAddress>> dnsLookup;

    @FunctionalInterface
    public interface DnsLookup {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    public HttpLetterboxdLinkResolver() {
        this(
                HttpClient.newBuilder()
                        .connectTimeout(TIMEOUT)
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build(),
                InetAddress::getAllByName
        );
    }

    public HttpLetterboxdLinkResolver(HttpClient httpClient, DnsLookup dnsLookup) {
        Objects.requireNonNull(httpClient, "httpClient must not be null");
        Objects.requireNonNull(dnsLookup, "dnsLookup must not be null");
        this.httpClient = httpClient;
        this.dnsLookup = host -> {
            try {
                return Arrays.asList(dnsLookup.resolve(host));
            } catch (UnknownHostException ex) {
                throw new IllegalStateException(ex);
            }
        };
    }

    @Override
    public ResolveOutcome resolve(String letterboxdUri) {
        if (letterboxdUri == null || letterboxdUri.isBlank()) {
            return new ResolveOutcome.NotFound();
        }
        URI current;
        try {
            current = URI.create(letterboxdUri.trim());
        } catch (IllegalArgumentException ex) {
            return new ResolveOutcome.Unavailable("Invalid Letterboxd URI");
        }

        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            String validationError = validateAllowedPublicUri(current);
            if (validationError != null) {
                return new ResolveOutcome.Unavailable(validationError);
            }
            HttpRequest request = HttpRequest.newBuilder(current)
                    .timeout(TIMEOUT)
                    .header("User-Agent", "AndRolling/1.0 (+https://androlling.app)")
                    .header("Accept", "text/html,application/xhtml+xml")
                    .GET()
                    .build();
            try {
                HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
                int status = response.statusCode();
                if (status >= 300 && status < 400) {
                    closeQuietly(response.body());
                    Optional<String> location = response.headers().firstValue("Location");
                    if (location.isEmpty() || location.get().isBlank()) {
                        return new ResolveOutcome.NotFound();
                    }
                    if (hop == MAX_REDIRECTS) {
                        return new ResolveOutcome.Unavailable("Too many redirects");
                    }
                    try {
                        current = current.resolve(location.get().trim());
                    } catch (IllegalArgumentException ex) {
                        return new ResolveOutcome.Unavailable("Invalid redirect location");
                    }
                    continue;
                }
                if (status == 403 || status == 429 || status >= 500) {
                    closeQuietly(response.body());
                    return new ResolveOutcome.RateLimited(status);
                }
                if (status == 404 || status == 410) {
                    closeQuietly(response.body());
                    return new ResolveOutcome.NotFound();
                }
                if (status < 200 || status >= 300) {
                    closeQuietly(response.body());
                    return new ResolveOutcome.Unavailable("Letterboxd HTTP " + status);
                }
                String html = readBoundedUtf8(response.body());
                return parseIdentifiers(html);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return new ResolveOutcome.Unavailable("Letterboxd lookup interrupted");
            } catch (IOException ex) {
                return new ResolveOutcome.Unavailable("Letterboxd request failed");
            }
        }
        return new ResolveOutcome.Unavailable("Too many redirects");
    }

    String validateAllowedPublicUri(URI uri) {
        if (uri == null || !uri.isAbsolute()) {
            return "Letterboxd URI must be absolute";
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme)) {
            return "Only HTTPS Letterboxd URIs are permitted";
        }
        if (uri.getRawUserInfo() != null) {
            return "Userinfo in URI is not permitted";
        }
        if (uri.getPort() != -1 && uri.getPort() != 443) {
            return "Non-standard port is not permitted";
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!ALLOWED_HOSTS.contains(host)) {
            return "Host is not in Letterboxd allowlist";
        }
        try {
            Iterable<InetAddress> addresses = dnsLookup.apply(host);
            boolean sawAny = false;
            for (InetAddress address : addresses) {
                sawAny = true;
                if (isDisallowedIp(address)) {
                    return "Resolved address is private or loopback";
                }
            }
            if (!sawAny) {
                return "Host did not resolve to any IP address";
            }
        } catch (RuntimeException ex) {
            return "Failed to resolve host";
        }
        return null;
    }

    static ResolveOutcome parseIdentifiers(String html) {
        if (html == null || html.isBlank()) {
            return new ResolveOutcome.NotFound();
        }
        Long tmdbId = null;
        MediaType mediaType = null;
        Matcher tmdbMatcher = TMDB_LINK_PATTERN.matcher(html);
        if (tmdbMatcher.find()) {
            try {
                long parsed = Long.parseLong(tmdbMatcher.group(2));
                if (parsed > 0) {
                    tmdbId = parsed;
                    mediaType = "tv".equalsIgnoreCase(tmdbMatcher.group(1))
                            ? MediaType.TV_SERIES
                            : MediaType.MOVIE;
                }
            } catch (NumberFormatException ignored) {
                tmdbId = null;
            }
        }
        ImdbId imdbId = null;
        Matcher imdbMatcher = IMDB_LINK_PATTERN.matcher(html);
        if (imdbMatcher.find()) {
            try {
                imdbId = new ImdbId(imdbMatcher.group(1));
            } catch (IllegalArgumentException ignored) {
                imdbId = null;
            }
        }
        if (tmdbId == null && imdbId == null) {
            return new ResolveOutcome.NotFound();
        }
        return new ResolveOutcome.Resolved(tmdbId, mediaType, imdbId);
    }

    private static boolean isDisallowedIp(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        if (address instanceof Inet6Address inet6) {
            byte[] bytes = inet6.getAddress();
            int firstByte = bytes[0] & 0xFF;
            if ((firstByte & 0xFE) == 0xFC) {
                return true;
            }
        }
        byte[] raw = address.getAddress();
        if (raw.length == 4) {
            int b0 = raw[0] & 0xFF;
            int b1 = raw[1] & 0xFF;
            if (b0 == 0 || (b0 == 100 && b1 >= 64 && b1 <= 127)) {
                return true;
            }
        }
        return false;
    }

    private static String readBoundedUtf8(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        try (InputStream body = stream) {
            byte[] buffer = new byte[8192];
            byte[] accumulated = new byte[MAX_BODY_BYTES];
            int total = 0;
            int read;
            while (total < MAX_BODY_BYTES && (read = body.read(buffer, 0, Math.min(buffer.length, MAX_BODY_BYTES - total))) != -1) {
                System.arraycopy(buffer, 0, accumulated, total, read);
                total += read;
            }
            return new String(accumulated, 0, total, StandardCharsets.UTF_8);
        }
    }

    private static void closeQuietly(InputStream stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.close();
        } catch (IOException ignored) {
        }
    }
}
