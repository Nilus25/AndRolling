package com.imdbselector.domain.valueobject;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

public record MediaEvaluationContext(
        boolean seen,
        boolean inProgress,
        boolean rated,
        ScoreSourcePreference scorePreference,
        MediaFilterSignals signals,
        Map<String, Set<MediaId>> resolvedListMediaIds
) {
    public MediaEvaluationContext {
        scorePreference = scorePreference == null ? ScoreSourcePreference.OMDB : scorePreference;
        signals = signals == null ? MediaFilterSignals.EMPTY : signals;
        resolvedListMediaIds = resolvedListMediaIds == null || resolvedListMediaIds.isEmpty()
                ? Map.of()
                : Map.copyOf(resolvedListMediaIds);
    }

    public MediaEvaluationContext(
            boolean seen,
            boolean inProgress,
            boolean rated,
            ScoreSourcePreference scorePreference,
            MediaFilterSignals signals
    ) {
        this(seen, inProgress, rated, scorePreference, signals, Map.of());
    }

    public boolean isInResolvedList(String rawRef, MediaId mediaId) {
        if (mediaId == null || resolvedListMediaIds.isEmpty()) {
            return false;
        }
        String key = normalizeListRefKey(rawRef);
        if (key.isEmpty()) {
            return false;
        }
        Set<MediaId> ids = resolvedListMediaIds.get(key);
        return ids != null && ids.contains(mediaId);
    }

    public static String normalizeListRefKey(String rawRef) {
        return rawRef == null ? "" : rawRef.trim().toLowerCase(Locale.ROOT);
    }

    public static MediaEvaluationContext anonymous() {
        return new MediaEvaluationContext(false, false, false, ScoreSourcePreference.OMDB, MediaFilterSignals.EMPTY, Map.of());
    }

    public static MediaEvaluationContext anonymous(
            ScoreSourcePreference scorePreference,
            MediaFilterSignals signals
    ) {
        return new MediaEvaluationContext(false, false, false, scorePreference, signals, Map.of());
    }

    public static MediaEvaluationContext of(
            boolean seen,
            boolean inProgress,
            boolean rated,
            ScoreSourcePreference scorePreference,
            MediaFilterSignals signals
    ) {
        return new MediaEvaluationContext(seen, inProgress, rated, scorePreference, signals, Map.of());
    }

    public static MediaEvaluationContext of(
            boolean seen,
            boolean inProgress,
            boolean rated,
            ScoreSourcePreference scorePreference,
            MediaFilterSignals signals,
            Map<String, Set<MediaId>> resolvedListMediaIds
    ) {
        return new MediaEvaluationContext(seen, inProgress, rated, scorePreference, signals, resolvedListMediaIds);
    }
}
