package com.imdbselector.infrastructure.adapter.out.catalog;

import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class CompositeMediaCatalogAdapter implements MediaCatalogLookupPort {
    private final TmdbCatalogClient tmdbClient;
    private final OmdbCatalogClient omdbClient;

    public CompositeMediaCatalogAdapter(TmdbCatalogClient tmdbClient, OmdbCatalogClient omdbClient) {
        this.tmdbClient = Objects.requireNonNull(tmdbClient, "tmdbClient must not be null");
        this.omdbClient = Objects.requireNonNull(omdbClient, "omdbClient must not be null");
    }

    @Override
    public LookupOutcome lookupByImdbId(ImdbId imdbId) {
        return lookupByImdbId(imdbId, null);
    }

    @Override
    public LookupOutcome lookupByImdbId(ImdbId imdbId, MediaType preferredType) {
        Objects.requireNonNull(imdbId, "imdbId must not be null");
        LookupOutcome tmdbOutcome = tmdbClient.lookupByImdbId(imdbId, preferredType);
        if (tmdbOutcome instanceof LookupOutcome.Found found) {
            if (omdbClient.isConfigured() && omdbClient.hasRemainingBudget()) {
                MediaItem enriched = omdbClient.enrichRatings(found.item())
                        .map(RatingEnrichment::item)
                        .orElse(found.item());
                return new LookupOutcome.Found(enriched, found.enrichment());
            }
            return tmdbOutcome;
        }
        if ((tmdbOutcome instanceof LookupOutcome.NotFound || tmdbOutcome instanceof LookupOutcome.Unavailable)
                && omdbClient.isConfigured()) {
            return omdbClient.lookupByImdbId(imdbId);
        }
        return tmdbOutcome;
    }

    @Override
    public LookupOutcome lookupPrimaryByImdbId(ImdbId imdbId, MediaType preferredType) {
        Objects.requireNonNull(imdbId, "imdbId must not be null");
        return tmdbClient.lookupByImdbId(imdbId, preferredType);
    }

    @Override
    public LookupOutcome lookupByTmdbId(long externalId, MediaType mediaType) {
        return tmdbClient.lookupByTmdbId(externalId, mediaType);
    }

    @Override
    public Optional<CollectionDetails> fetchCollection(long collectionId) {
        return tmdbClient.fetchCollection(collectionId);
    }

    @Override
    public List<CatalogSearchHit> searchByText(String query, int limit) {
        return tmdbClient.searchByText(query, limit);
    }

    @Override
    public List<CatalogSearchHit> searchByText(String query, SearchScope scope, int limit) {
        return tmdbClient.searchByText(query, scope, limit);
    }

    @Override
    public SearchOutcome searchByTitleAndYear(
            String query,
            Integer releaseYear,
            SearchScope scope,
            int limit
    ) {
        return tmdbClient.searchByTitleAndYear(query, releaseYear, scope, limit);
    }

    @Override
    public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
        return tmdbClient.discoverPage(feedName, page, minVotes);
    }

    @Override
    public Optional<RatingEnrichment> enrichRatings(MediaItem existing) {
        return omdbClient.enrichRatings(existing);
    }
}
