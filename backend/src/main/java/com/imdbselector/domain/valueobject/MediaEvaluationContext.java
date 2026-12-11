package com.imdbselector.domain.valueobject;

public record MediaEvaluationContext(
        boolean seen,
        boolean inProgress,
        boolean rated,
        ScoreSourcePreference scorePreference,
        MediaFilterSignals signals
) {
    public MediaEvaluationContext {
        scorePreference = scorePreference == null ? ScoreSourcePreference.OMDB : scorePreference;
        signals = signals == null ? MediaFilterSignals.EMPTY : signals;
    }

    public static MediaEvaluationContext anonymous() {
        return new MediaEvaluationContext(false, false, false, ScoreSourcePreference.OMDB, MediaFilterSignals.EMPTY);
    }

    public static MediaEvaluationContext anonymous(
            ScoreSourcePreference scorePreference,
            MediaFilterSignals signals
    ) {
        return new MediaEvaluationContext(false, false, false, scorePreference, signals);
    }

    public static MediaEvaluationContext of(
            boolean seen,
            boolean inProgress,
            boolean rated,
            ScoreSourcePreference scorePreference,
            MediaFilterSignals signals
    ) {
        return new MediaEvaluationContext(seen, inProgress, rated, scorePreference, signals);
    }
}
