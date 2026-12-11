package com.imdbselector.domain.valueobject;

import java.util.Objects;

public sealed interface WatchlistOperationSpec
        permits WatchlistOperationSpec.Copy,
                WatchlistOperationSpec.BinarySetOp,
                WatchlistOperationSpec.FilterSlice {

    WatchlistOperationMode mode();

    WatchlistTarget primarySource();

    record Copy(WatchlistTarget source) implements WatchlistOperationSpec {
        public Copy {
            Objects.requireNonNull(source, "source must not be null");
        }

        @Override
        public WatchlistOperationMode mode() {
            return WatchlistOperationMode.COPY;
        }

        @Override
        public WatchlistTarget primarySource() {
            return source;
        }
    }

    record BinarySetOp(
            WatchlistOperationMode operator,
            WatchlistTarget sourceA,
            WatchlistTarget sourceB
    ) implements WatchlistOperationSpec {
        public BinarySetOp {
            Objects.requireNonNull(operator, "operator must not be null");
            if (!operator.requiresSecondSource()) {
                throw new IllegalArgumentException("BinarySetOp requires UNION, INTERSECTION, or DIFFERENCE, got: " + operator);
            }
            Objects.requireNonNull(sourceA, "sourceA must not be null");
            Objects.requireNonNull(sourceB, "sourceB must not be null");
        }

        @Override
        public WatchlistOperationMode mode() {
            return operator;
        }

        @Override
        public WatchlistTarget primarySource() {
            return sourceA;
        }
    }

    record FilterSlice(
            WatchlistTarget source,
            FilterCriteria criteria
    ) implements WatchlistOperationSpec {
        public FilterSlice {
            Objects.requireNonNull(source, "source must not be null");
            criteria = criteria == null ? FilterCriteria.unfiltered() : criteria;
        }

        @Override
        public WatchlistOperationMode mode() {
            return WatchlistOperationMode.FILTER_SLICE;
        }

        @Override
        public WatchlistTarget primarySource() {
            return source;
        }
    }
}
