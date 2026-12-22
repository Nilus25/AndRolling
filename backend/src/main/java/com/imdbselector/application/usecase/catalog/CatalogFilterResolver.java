package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogSearchReadPort.CatalogFilterContext;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.watchlist.AccessibleWatchlistReferenceResolver;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class CatalogFilterResolver {
    private CatalogFilterResolver() {
    }

    static CatalogFilterContext resolve(
            FilterCriteria criteria,
            UserId actorId,
            UserRepository userRepository,
            AccessibleWatchlistReferenceResolver listReferenceResolver,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        if (criteria == null) {
            return null;
        }
        FilterCriteria effectiveCriteria = actorId == null ? criteria.forGuest() : criteria;
        boolean needSubscriptions = effectiveCriteria.onlyOnMySubscriptions()
                || effectiveCriteria.compiledQuery() != null;
        boolean needUserLookup = actorId != null
                && userRepository != null
                && (effectiveCriteria.watchRegion() == null
                || (effectiveCriteria.subscriptions().isEmpty() && needSubscriptions));
        Optional<User> actor = needUserLookup ? userRepository.findById(actorId) : Optional.empty();
        RegionCode fallbackRegion = defaultWatchRegion == null ? RegionCode.of("ES") : defaultWatchRegion;
        RegionCode effectiveRegion = effectiveCriteria.watchRegion() != null
                ? effectiveCriteria.watchRegion()
                : actor.map(User::watchRegion).orElse(fallbackRegion);
        Set<UserSubscription> effectiveSubscriptions = !effectiveCriteria.subscriptions().isEmpty()
                ? effectiveCriteria.subscriptions()
                : actor.map(User::subscriptions).orElse(Set.of());
        ScoreSourcePreference effectivePreference = scoreSourcePreference == null
                ? ScoreSourcePreference.OMDB
                : scoreSourcePreference;
        Map<String, WatchlistTarget> resolvedListTargets = listReferenceResolver == null
                ? Map.of()
                : listReferenceResolver.resolveForSql(effectiveCriteria, actorId);
        return new CatalogFilterContext(
                effectiveCriteria,
                actorId,
                effectiveRegion,
                effectiveSubscriptions,
                effectivePreference,
                resolvedListTargets
        );
    }
}
