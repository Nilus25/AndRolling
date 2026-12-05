package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.MediaFilterLookupPort;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.query.QueryExpression;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.UserSubscription;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public record FilterSignalRequirements(
        boolean needPeople,
        boolean needStudios,
        boolean needTags,
        boolean needProviderNames,
        boolean needSubscriptionOffers
) {
    public boolean anyRequired() {
        return needPeople || needStudios || needTags || needProviderNames || needSubscriptionOffers;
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
        RegionCode effectiveRegion = criteria != null && criteria.watchRegion() != null
                ? criteria.watchRegion()
                : (actor != null && actor.watchRegion() != null ? actor.watchRegion() : defaultWatchRegion);
        Set<UserSubscription> subscriptions = Set.of();
        if (req.needSubscriptionOffers()) {
            if (criteria != null && !criteria.subscriptions().isEmpty()) {
                subscriptions = criteria.subscriptions();
            } else if (actor != null) {
                subscriptions = actor.subscriptions();
            }
        }
        return mediaFilterLookupPort.loadSignals(
                candidateIds,
                effectiveRegion,
                req.needPeople(),
                req.needStudios(),
                req.needTags(),
                req.needProviderNames(),
                subscriptions
        );
    }

    public static FilterSignalRequirements from(FilterCriteria criteria) {
        if (criteria == null) {
            return new FilterSignalRequirements(false, false, false, false, false);
        }
        boolean needPeople = !criteria.keywords().isEmpty() || criteria.quickSearch() != null;
        boolean needStudios = needPeople;
        boolean needTags = needPeople;
        boolean needProviderNames = false;
        boolean needSubscriptionOffers = criteria.onlyOnMySubscriptions();

        if (criteria.compiledQuery() != null) {
            Flags flags = new Flags(needPeople, needStudios, needTags, needProviderNames, needSubscriptionOffers);
            visit(criteria.compiledQuery(), flags);
            return new FilterSignalRequirements(
                    flags.needPeople,
                    flags.needStudios,
                    flags.needTags,
                    flags.needProviderNames,
                    flags.needSubscriptionOffers
            );
        }
        return new FilterSignalRequirements(needPeople, needStudios, needTags, needProviderNames, needSubscriptionOffers);
    }

    private static void visit(QueryExpression expr, Flags flags) {
        switch (expr) {
            case QueryExpression.And and -> {
                visit(and.left(), flags);
                visit(and.right(), flags);
            }
            case QueryExpression.Or or -> {
                visit(or.left(), flags);
                visit(or.right(), flags);
            }
            case QueryExpression.Not not -> visit(not.operand(), flags);
            case QueryExpression.SubscriptionMatch ignored -> flags.needSubscriptionOffers = true;
            case QueryExpression.TextMatch textMatch -> {
                switch (textMatch.field()) {
                    case KEYWORD -> {
                        flags.needPeople = true;
                        flags.needStudios = true;
                        flags.needTags = true;
                    }
                    case DIRECTOR, PERSON, ACTOR, WRITER, COMPOSER, CINEMATOGRAPHER, CREATOR -> flags.needPeople = true;
                    case STUDIO -> flags.needStudios = true;
                    case TAG -> flags.needTags = true;
                    case PROVIDER -> flags.needProviderNames = true;
                    case TITLE, COUNTRY, LANGUAGE, CERTIFICATION, SERIES_STATUS, AWARDS -> {
                    }
                }
            }
            case QueryExpression.GenreMatch ignored -> {
            }
            case QueryExpression.MediaTypeMatch ignored -> {
            }
            case QueryExpression.NumericComparison ignored -> {
            }
            case QueryExpression.SeenMatch ignored -> {
            }
            case QueryExpression.StartedMatch ignored -> {
            }
            case QueryExpression.RatedMatch ignored -> {
            }
            case QueryExpression.SequelMatch ignored -> {
            }
        }
    }

    private static final class Flags {
        boolean needPeople;
        boolean needStudios;
        boolean needTags;
        boolean needProviderNames;
        boolean needSubscriptionOffers;

        Flags(
                boolean needPeople,
                boolean needStudios,
                boolean needTags,
                boolean needProviderNames,
                boolean needSubscriptionOffers
        ) {
            this.needPeople = needPeople;
            this.needStudios = needStudios;
            this.needTags = needTags;
            this.needProviderNames = needProviderNames;
            this.needSubscriptionOffers = needSubscriptionOffers;
        }
    }
}
