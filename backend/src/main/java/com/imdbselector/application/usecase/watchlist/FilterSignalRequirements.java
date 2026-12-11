package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.SignalFacet;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public record FilterSignalRequirements(Set<SignalFacet> facets) {
    public FilterSignalRequirements {
        facets = (facets == null || facets.isEmpty())
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(facets));
    }

    public boolean anyRequired() {
        return !facets.isEmpty();
    }

    public boolean requiresFacet(SignalFacet facet) {
        return facets.contains(facet);
    }

    public static Map<MediaId, MediaFilterSignals> loadSignalsIfNeeded(
            MediaFilterLookupPort mediaFilterLookupPort,
            List<MediaItem> items,
            FilterCriteria criteria,
            User actor,
            RegionCode defaultWatchRegion
    ) {
        if (mediaFilterLookupPort == null || items == null || items.isEmpty()) {
            return Map.of();
        }
        FilterSignalRequirements req = from(criteria);
        if (!req.anyRequired()) {
            return Map.of();
        }
        Set<MediaId> candidateIds = items.stream()
                .map(MediaItem::id)
                .collect(Collectors.toSet());
        UserId actorId = actor == null ? null : actor.id();
        RegionCode effectiveRegion = criteria != null && criteria.watchRegion() != null
                ? criteria.watchRegion()
                : (actor != null && actor.watchRegion() != null ? actor.watchRegion() : defaultWatchRegion);
        Set<UserSubscription> subscriptions = Set.of();
        if (req.requiresFacet(SignalFacet.SUBSCRIPTION_OFFERS)) {
            if (criteria != null && !criteria.subscriptions().isEmpty()) {
                subscriptions = criteria.subscriptions();
            } else if (actor != null) {
                subscriptions = actor.subscriptions();
            }
        }
        return mediaFilterLookupPort.loadSignals(
                candidateIds,
                actorId,
                effectiveRegion,
                req.facets(),
                subscriptions
        );
    }

    public static FilterSignalRequirements from(FilterCriteria criteria) {
        if (criteria == null) {
            return new FilterSignalRequirements(Set.of());
        }
        EnumSet<SignalFacet> required = EnumSet.noneOf(SignalFacet.class);
        if (!criteria.keywords().isEmpty() || criteria.quickSearch() != null) {
            required.add(SignalFacet.PEOPLE);
            required.add(SignalFacet.STUDIOS);
            required.add(SignalFacet.TAGS);
        }
        if (criteria.excludeSequels()) {
            required.add(SignalFacet.PREVIOUS_PART_SEEN);
        }
        if (criteria.onlyOnMySubscriptions()) {
            required.add(SignalFacet.SUBSCRIPTION_OFFERS);
        }
        if (criteria.compiledQuery() != null) {
            required.addAll(criteria.compiledQuery().requiredFacets());
        }
        return new FilterSignalRequirements(required);
    }
}
