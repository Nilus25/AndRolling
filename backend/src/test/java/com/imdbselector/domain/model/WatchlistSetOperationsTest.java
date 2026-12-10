package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.WatchlistOperationMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WatchlistSetOperationsTest {

    @Test
    void computesCopyUnionIntersectionAndDifferencePreservingOrderAndDeduplicating() {
        MediaId m1 = MediaId.random();
        MediaId m2 = MediaId.random();
        MediaId m3 = MediaId.random();
        MediaId m4 = MediaId.random();

        List<MediaId> listA = List.of(m1, m2, m1, m3);
        List<MediaId> listB = List.of(m3, m4, m2);

        assertThat(WatchlistSetOperations.compute(WatchlistOperationMode.COPY, listA, listB))
                .containsExactly(m1, m2, m3);
        assertThat(WatchlistSetOperations.compute(WatchlistOperationMode.FILTER_SLICE, listA, null))
                .containsExactly(m1, m2, m3);
        assertThat(WatchlistSetOperations.compute(WatchlistOperationMode.UNION, listA, listB))
                .containsExactly(m1, m2, m3, m4);
        assertThat(WatchlistSetOperations.compute(WatchlistOperationMode.INTERSECTION, listA, listB))
                .containsExactly(m2, m3);
        assertThat(WatchlistSetOperations.compute(WatchlistOperationMode.DIFFERENCE, listA, listB))
                .containsExactly(m1);
        assertThat(WatchlistSetOperations.compute(WatchlistOperationMode.DIFFERENCE, listB, listA))
                .containsExactly(m4);
    }

    @Test
    void diffAgainstTargetSplitsNewAndDuplicateIdentifiers() {
        MediaId m1 = MediaId.random();
        MediaId m2 = MediaId.random();
        MediaId m3 = MediaId.random();

        WatchlistSetOperations.DiffResult diff = WatchlistSetOperations.diffAgainstTarget(
                List.of(m1, m2, m3, m2),
                List.of(m2)
        );

        assertThat(diff.newIds()).containsExactly(m1, m3);
        assertThat(diff.duplicateIds()).containsExactly(m2);
    }
}
