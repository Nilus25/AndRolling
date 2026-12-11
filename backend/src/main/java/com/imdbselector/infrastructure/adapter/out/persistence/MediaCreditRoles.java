package com.imdbselector.infrastructure.adapter.out.persistence;

import org.jooq.Condition;
import org.jooq.Field;
import org.jooq.impl.DSL;

import java.math.BigDecimal;
import java.util.List;

import static com.imdbselector.infrastructure.jooq.Tables.MEDIA_ITEMS;

final class MediaCreditRoles {
    static final List<String> DIRECTOR_ROLES = List.of("DIRECTOR");
    static final List<String> ACTOR_ROLES = List.of("ACTOR", "CAST");
    static final List<String> WRITER_ROLES = List.of("WRITER");
    static final List<String> COMPOSER_ROLES = List.of("COMPOSER", "ORIGINAL_MUSIC_COMPOSER");
    static final List<String> CINEMATOGRAPHER_ROLES = List.of("CINEMATOGRAPHER", "DIRECTOR_OF_PHOTOGRAPHY");
    static final List<String> CREATOR_ROLES = List.of("CREATOR");

    private MediaCreditRoles() {
    }

    static Field<BigDecimal> appRatingField() {
        return DSL.when(
                MEDIA_ITEMS.APP_RATING_COUNT.gt(0).and(MEDIA_ITEMS.APP_RATING_SUM.isNotNull()),
                DSL.round(
                        MEDIA_ITEMS.APP_RATING_SUM.cast(BigDecimal.class)
                                .div(DSL.nullif(MEDIA_ITEMS.APP_RATING_COUNT, 0).cast(BigDecimal.class)),
                        2
                )
        ).otherwise((BigDecimal) null);
    }

    static Condition unratedCondition() {
        return MEDIA_ITEMS.RATED.isNull()
                .or(DSL.trim(MEDIA_ITEMS.RATED).eq(""))
                .or(MEDIA_ITEMS.RATED.equalIgnoreCase("unrated"))
                .or(MEDIA_ITEMS.RATED.equalIgnoreCase("n/a"));
    }
}
