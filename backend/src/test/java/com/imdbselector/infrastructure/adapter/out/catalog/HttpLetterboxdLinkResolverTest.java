package com.imdbselector.infrastructure.adapter.out.catalog;

import com.imdbselector.application.port.out.LetterboxdLinkResolverPort.ResolveOutcome;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;

import static org.assertj.core.api.Assertions.assertThat;

class HttpLetterboxdLinkResolverTest {

    @Test
    void enforcesStrictHttpsAllowlistAndBlocksPrivateIps() {
        HttpClient client = HttpClient.newHttpClient();
        HttpLetterboxdLinkResolver publicResolver = new HttpLetterboxdLinkResolver(
                client,
                host -> new InetAddress[]{InetAddress.getByAddress(host, new byte[]{104, 16, 10, 1})}
        );

        assertThat(publicResolver.validateAllowedPublicUri(URI.create("https://boxd.it/29Qy"))).isNull();
        assertThat(publicResolver.validateAllowedPublicUri(URI.create("https://letterboxd.com/film/dune/"))).isNull();
        assertThat(publicResolver.validateAllowedPublicUri(URI.create("http://boxd.it/29Qy"))).isNotNull();
        assertThat(publicResolver.validateAllowedPublicUri(URI.create("https://evil.example/29Qy"))).isNotNull();
        assertThat(publicResolver.validateAllowedPublicUri(URI.create("https://user:pass@boxd.it/29Qy"))).isNotNull();
        assertThat(publicResolver.validateAllowedPublicUri(URI.create("https://boxd.it:8443/29Qy"))).isNotNull();

        HttpLetterboxdLinkResolver privateIpResolver = new HttpLetterboxdLinkResolver(
                client,
                host -> new InetAddress[]{InetAddress.getByAddress(host, new byte[]{127, 0, 0, 1})}
        );
        assertThat(privateIpResolver.validateAllowedPublicUri(URI.create("https://boxd.it/29Qy")))
                .contains("private or loopback");

        HttpLetterboxdLinkResolver metadataIpResolver = new HttpLetterboxdLinkResolver(
                client,
                host -> new InetAddress[]{InetAddress.getByAddress(host, new byte[]{(byte) 169, (byte) 254, (byte) 169, (byte) 254})}
        );
        assertThat(metadataIpResolver.validateAllowedPublicUri(URI.create("https://letterboxd.com/film/x")))
                .contains("private or loopback");
    }

    @Test
    void extractsTmdbMovieTvAndImdbIdentifiersFromHtml() {
        String movieHtml = "<a href=\"https://www.themoviedb.org/movie/673/\">TMDB</a>"
                + "<a href=\"https://www.imdb.com/title/tt0304141/maindetails\">IMDb</a>";
        ResolveOutcome movieOutcome = HttpLetterboxdLinkResolver.parseIdentifiers(movieHtml);
        assertThat(movieOutcome).isInstanceOf(ResolveOutcome.Resolved.class);
        ResolveOutcome.Resolved resolvedMovie = (ResolveOutcome.Resolved) movieOutcome;
        assertThat(resolvedMovie.tmdbId()).isEqualTo(673L);
        assertThat(resolvedMovie.mediaType()).isEqualTo(MediaType.MOVIE);
        assertThat(resolvedMovie.imdbId()).isEqualTo(new ImdbId("tt0304141"));

        String tvHtml = "<a href=\"https://www.themoviedb.org/tv/87739\">TMDB</a>";
        ResolveOutcome tvOutcome = HttpLetterboxdLinkResolver.parseIdentifiers(tvHtml);
        assertThat(tvOutcome).isInstanceOf(ResolveOutcome.Resolved.class);
        ResolveOutcome.Resolved resolvedTv = (ResolveOutcome.Resolved) tvOutcome;
        assertThat(resolvedTv.tmdbId()).isEqualTo(87739L);
        assertThat(resolvedTv.mediaType()).isEqualTo(MediaType.TV_SERIES);
        assertThat(resolvedTv.imdbId()).isNull();
    }
}
