package com.imdbselector.domain.valueobject;

import java.util.List;
import java.util.Set;

public record MediaFilterSignals(
        Set<String> creditedPeopleLower,
        Set<String> directorsLower,
        Set<String> actorsLower,
        Set<String> writersLower,
        Set<String> composersLower,
        Set<String> cinematographersLower,
        Set<String> creatorsLower,
        Set<String> studiosLower,
        Set<String> tagsLower,
        Set<String> providerNamesLower,
        List<MatchedStreamingOffer> regionOffers,
        boolean previousPartSeen
) {
    public static final MediaFilterSignals EMPTY = new MediaFilterSignals(
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            List.of(),
            false
    );

    public MediaFilterSignals(
            Set<String> creditedPeopleLower,
            Set<String> directorsLower,
            Set<String> actorsLower,
            Set<String> writersLower,
            Set<String> composersLower,
            Set<String> cinematographersLower,
            Set<String> creatorsLower,
            Set<String> studiosLower,
            Set<String> tagsLower,
            Set<String> providerNamesLower,
            List<MatchedStreamingOffer> regionOffers
    ) {
        this(
                creditedPeopleLower,
                directorsLower,
                actorsLower,
                writersLower,
                composersLower,
                cinematographersLower,
                creatorsLower,
                studiosLower,
                tagsLower,
                providerNamesLower,
                regionOffers,
                false
        );
    }

    public MediaFilterSignals {
        creditedPeopleLower = creditedPeopleLower == null ? Set.of() : Set.copyOf(creditedPeopleLower);
        directorsLower = directorsLower == null ? Set.of() : Set.copyOf(directorsLower);
        actorsLower = actorsLower == null ? Set.of() : Set.copyOf(actorsLower);
        writersLower = writersLower == null ? Set.of() : Set.copyOf(writersLower);
        composersLower = composersLower == null ? Set.of() : Set.copyOf(composersLower);
        cinematographersLower = cinematographersLower == null ? Set.of() : Set.copyOf(cinematographersLower);
        creatorsLower = creatorsLower == null ? Set.of() : Set.copyOf(creatorsLower);
        studiosLower = studiosLower == null ? Set.of() : Set.copyOf(studiosLower);
        tagsLower = tagsLower == null ? Set.of() : Set.copyOf(tagsLower);
        providerNamesLower = providerNamesLower == null ? Set.of() : Set.copyOf(providerNamesLower);
        regionOffers = regionOffers == null ? List.of() : List.copyOf(regionOffers);
    }

    public MediaFilterSignals withPreviousPartSeen(boolean seen) {
        if (this.previousPartSeen == seen) {
            return this;
        }
        return new MediaFilterSignals(
                creditedPeopleLower,
                directorsLower,
                actorsLower,
                writersLower,
                composersLower,
                cinematographersLower,
                creatorsLower,
                studiosLower,
                tagsLower,
                providerNamesLower,
                regionOffers,
                seen
        );
    }

    public boolean matchesUnifiedKeyword(String lowerNeedle) {
        return containsSubstr(creditedPeopleLower, lowerNeedle)
                || containsSubstr(studiosLower, lowerNeedle)
                || containsSubstr(tagsLower, lowerNeedle);
    }

    public static boolean containsSubstr(Set<String> valuesLower, String lowerNeedle) {
        if (valuesLower == null || valuesLower.isEmpty()) {
            return false;
        }
        for (String value : valuesLower) {
            if (value.contains(lowerNeedle)) {
                return true;
            }
        }
        return false;
    }
}
