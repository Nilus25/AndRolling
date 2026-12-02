package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.TelemetryRepository;
import com.imdbselector.domain.telemetry.DeviceClass;
import com.imdbselector.domain.telemetry.TelemetryEvent;
import com.imdbselector.domain.telemetry.TelemetryEventName;
import com.imdbselector.domain.telemetry.TelemetryRange;
import com.imdbselector.domain.telemetry.TelemetryRoute;
import com.imdbselector.domain.telemetry.TelemetrySummary;
import com.imdbselector.domain.telemetry.VitalMetricName;
import com.imdbselector.domain.telemetry.WebVitalSample;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record3;
import org.jooq.Record4;
import org.jooq.Record5;
import org.jooq.Record6;
import org.jooq.impl.DSL;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import static com.imdbselector.infrastructure.jooq.Tables.TELEMETRY_DAILY_EVENTS;
import static com.imdbselector.infrastructure.jooq.Tables.TELEMETRY_DAILY_VITALS;
import static com.imdbselector.infrastructure.jooq.Tables.TELEMETRY_HOURLY_EVENTS;
import static com.imdbselector.infrastructure.jooq.Tables.TELEMETRY_HOURLY_VITALS;

public final class JooqTelemetryRepository implements TelemetryRepository {
    private final DSLContext dsl;

    public JooqTelemetryRepository(DSLContext dsl) {
        this.dsl = Objects.requireNonNull(dsl, "dsl must not be null");
    }

    @Override
    public void incrementEvent(Instant hourBucketUtc, LocalDate dayUtc, TelemetryEvent event) {
        OffsetDateTime hourOffset = hourBucketUtc.atOffset(ZoneOffset.UTC);
        String eventName = event.eventName().wireName();
        String dimensionKey = event.dimensionKey();

        dsl.insertInto(TELEMETRY_HOURLY_EVENTS)
                .set(TELEMETRY_HOURLY_EVENTS.HOUR_TS, hourOffset)
                .set(TELEMETRY_HOURLY_EVENTS.EVENT_NAME, eventName)
                .set(TELEMETRY_HOURLY_EVENTS.DIMENSION_KEY, dimensionKey)
                .set(TELEMETRY_HOURLY_EVENTS.EVENT_COUNT, 1L)
                .onConflict(
                        TELEMETRY_HOURLY_EVENTS.HOUR_TS,
                        TELEMETRY_HOURLY_EVENTS.EVENT_NAME,
                        TELEMETRY_HOURLY_EVENTS.DIMENSION_KEY
                )
                .doUpdate()
                .set(TELEMETRY_HOURLY_EVENTS.EVENT_COUNT, TELEMETRY_HOURLY_EVENTS.EVENT_COUNT.plus(1L))
                .execute();

        dsl.insertInto(TELEMETRY_DAILY_EVENTS)
                .set(TELEMETRY_DAILY_EVENTS.DAY, dayUtc)
                .set(TELEMETRY_DAILY_EVENTS.EVENT_NAME, eventName)
                .set(TELEMETRY_DAILY_EVENTS.DIMENSION_KEY, dimensionKey)
                .set(TELEMETRY_DAILY_EVENTS.EVENT_COUNT, 1L)
                .onConflict(
                        TELEMETRY_DAILY_EVENTS.DAY,
                        TELEMETRY_DAILY_EVENTS.EVENT_NAME,
                        TELEMETRY_DAILY_EVENTS.DIMENSION_KEY
                )
                .doUpdate()
                .set(TELEMETRY_DAILY_EVENTS.EVENT_COUNT, TELEMETRY_DAILY_EVENTS.EVENT_COUNT.plus(1L))
                .execute();
    }

    @Override
    public void incrementVital(Instant hourBucketUtc, LocalDate dayUtc, WebVitalSample sample) {
        OffsetDateTime hourOffset = hourBucketUtc.atOffset(ZoneOffset.UTC);
        String route = sample.route().path();
        String metric = sample.metricName().wireName();
        String device = sample.deviceClass().wireName();
        int bucketIndex = sample.bucketIndex();

        dsl.insertInto(TELEMETRY_HOURLY_VITALS)
                .set(TELEMETRY_HOURLY_VITALS.HOUR_TS, hourOffset)
                .set(TELEMETRY_HOURLY_VITALS.ROUTE, route)
                .set(TELEMETRY_HOURLY_VITALS.METRIC_NAME, metric)
                .set(TELEMETRY_HOURLY_VITALS.DEVICE_CLASS, device)
                .set(TELEMETRY_HOURLY_VITALS.BUCKET_INDEX, bucketIndex)
                .set(TELEMETRY_HOURLY_VITALS.SAMPLE_COUNT, 1L)
                .onConflict(
                        TELEMETRY_HOURLY_VITALS.HOUR_TS,
                        TELEMETRY_HOURLY_VITALS.ROUTE,
                        TELEMETRY_HOURLY_VITALS.METRIC_NAME,
                        TELEMETRY_HOURLY_VITALS.DEVICE_CLASS,
                        TELEMETRY_HOURLY_VITALS.BUCKET_INDEX
                )
                .doUpdate()
                .set(TELEMETRY_HOURLY_VITALS.SAMPLE_COUNT, TELEMETRY_HOURLY_VITALS.SAMPLE_COUNT.plus(1L))
                .execute();

        dsl.insertInto(TELEMETRY_DAILY_VITALS)
                .set(TELEMETRY_DAILY_VITALS.DAY, dayUtc)
                .set(TELEMETRY_DAILY_VITALS.ROUTE, route)
                .set(TELEMETRY_DAILY_VITALS.METRIC_NAME, metric)
                .set(TELEMETRY_DAILY_VITALS.DEVICE_CLASS, device)
                .set(TELEMETRY_DAILY_VITALS.BUCKET_INDEX, bucketIndex)
                .set(TELEMETRY_DAILY_VITALS.SAMPLE_COUNT, 1L)
                .onConflict(
                        TELEMETRY_DAILY_VITALS.DAY,
                        TELEMETRY_DAILY_VITALS.ROUTE,
                        TELEMETRY_DAILY_VITALS.METRIC_NAME,
                        TELEMETRY_DAILY_VITALS.DEVICE_CLASS,
                        TELEMETRY_DAILY_VITALS.BUCKET_INDEX
                )
                .doUpdate()
                .set(TELEMETRY_DAILY_VITALS.SAMPLE_COUNT, TELEMETRY_DAILY_VITALS.SAMPLE_COUNT.plus(1L))
                .execute();
    }

    @Override
    public TelemetrySummary summarize(
            TelemetryRange range,
            Instant nowUtc,
            TelemetryRoute routeFilter,
            DeviceClass deviceFilter
    ) {
        List<EventRow> eventRows = fetchEventRows(range, nowUtc);
        Map<String, Long> eventTotals = new LinkedHashMap<>();
        for (TelemetryEventName name : TelemetryEventName.values()) {
            eventTotals.put(name.wireName(), 0L);
        }
        Map<String, Long> breakdownMap = new HashMap<>();
        TreeMap<Instant, MutableSeriesCounts> seriesMap = new TreeMap<>();

        for (EventRow row : eventRows) {
            eventTotals.merge(row.eventName(), row.count(), Long::sum);
            breakdownMap.merge(row.eventName() + "\u0000" + row.dimensionKey(), row.count(), Long::sum);
            Instant displayBucket = alignBucket(row.bucketStart(), range);
            MutableSeriesCounts counts = seriesMap.computeIfAbsent(displayBucket, ignored -> new MutableSeriesCounts());
            counts.add(row.eventName(), row.count());
        }

        List<TelemetrySummary.EventBreakdown> breakdowns = new ArrayList<>();
        for (Map.Entry<String, Long> entry : breakdownMap.entrySet()) {
            String[] parts = entry.getKey().split("\u0000", 2);
            breakdowns.add(new TelemetrySummary.EventBreakdown(parts[0], parts[1], entry.getValue()));
        }
        breakdowns.sort(Comparator.comparingLong(TelemetrySummary.EventBreakdown::count).reversed()
                .thenComparing(TelemetrySummary.EventBreakdown::eventName));

        List<TelemetrySummary.TimeSeriesPoint> timeSeries = new ArrayList<>();
        for (Map.Entry<Instant, MutableSeriesCounts> entry : seriesMap.entrySet()) {
            MutableSeriesCounts counts = entry.getValue();
            timeSeries.add(new TelemetrySummary.TimeSeriesPoint(
                    entry.getKey(),
                    counts.guideCtaClicks,
                    counts.guestActivations,
                    counts.signups,
                    counts.spinsCompleted,
                    counts.titleActions
            ));
        }

        List<VitalRow> vitalRows = fetchVitalRows(range, nowUtc, routeFilter, deviceFilter);
        List<TelemetrySummary.VitalSummary> vitals = aggregateVitals(vitalRows, range);

        return new TelemetrySummary(
                range,
                range.bucketLabel(),
                eventTotals,
                breakdowns,
                timeSeries,
                vitals
        );
    }

    @Override
    public long pruneOlderThan(Instant hourlyCutoffUtc, LocalDate dailyCutoffUtc) {
        OffsetDateTime hourlyCutoff = hourlyCutoffUtc.atOffset(ZoneOffset.UTC);
        long deleted = 0L;
        deleted += dsl.deleteFrom(TELEMETRY_HOURLY_EVENTS)
                .where(TELEMETRY_HOURLY_EVENTS.HOUR_TS.lt(hourlyCutoff))
                .execute();
        deleted += dsl.deleteFrom(TELEMETRY_HOURLY_VITALS)
                .where(TELEMETRY_HOURLY_VITALS.HOUR_TS.lt(hourlyCutoff))
                .execute();
        deleted += dsl.deleteFrom(TELEMETRY_DAILY_EVENTS)
                .where(TELEMETRY_DAILY_EVENTS.DAY.lt(dailyCutoffUtc))
                .execute();
        deleted += dsl.deleteFrom(TELEMETRY_DAILY_VITALS)
                .where(TELEMETRY_DAILY_VITALS.DAY.lt(dailyCutoffUtc))
                .execute();
        return deleted;
    }

    private List<EventRow> fetchEventRows(TelemetryRange range, Instant nowUtc) {
        if (range.isHourlySource()) {
            long hours = range == TelemetryRange.H24 ? 24L : 7L * 24L;
            OffsetDateTime since = nowUtc.minus(hours, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS).atOffset(ZoneOffset.UTC);
            List<Record4<OffsetDateTime, String, String, Long>> rows = dsl.select(
                            TELEMETRY_HOURLY_EVENTS.HOUR_TS,
                            TELEMETRY_HOURLY_EVENTS.EVENT_NAME,
                            TELEMETRY_HOURLY_EVENTS.DIMENSION_KEY,
                            TELEMETRY_HOURLY_EVENTS.EVENT_COUNT
                    )
                    .from(TELEMETRY_HOURLY_EVENTS)
                    .where(TELEMETRY_HOURLY_EVENTS.HOUR_TS.ge(since))
                    .fetch();
            List<EventRow> result = new ArrayList<>(rows.size());
            for (Record4<OffsetDateTime, String, String, Long> row : rows) {
                result.add(new EventRow(row.value1().toInstant(), row.value2(), row.value3(), row.value4()));
            }
            return result;
        }
        LocalDate sinceDay = resolveSinceDay(range, nowUtc);
        List<Record4<LocalDate, String, String, Long>> rows = dsl.select(
                        TELEMETRY_DAILY_EVENTS.DAY,
                        TELEMETRY_DAILY_EVENTS.EVENT_NAME,
                        TELEMETRY_DAILY_EVENTS.DIMENSION_KEY,
                        TELEMETRY_DAILY_EVENTS.EVENT_COUNT
                )
                .from(TELEMETRY_DAILY_EVENTS)
                .where(TELEMETRY_DAILY_EVENTS.DAY.ge(sinceDay))
                .fetch();
        List<EventRow> result = new ArrayList<>(rows.size());
        for (Record4<LocalDate, String, String, Long> row : rows) {
            result.add(new EventRow(row.value1().atStartOfDay(ZoneOffset.UTC).toInstant(), row.value2(), row.value3(), row.value4()));
        }
        return result;
    }

    private List<VitalRow> fetchVitalRows(
            TelemetryRange range,
            Instant nowUtc,
            TelemetryRoute routeFilter,
            DeviceClass deviceFilter
    ) {
        if (range.isHourlySource()) {
            long hours = range == TelemetryRange.H24 ? 24L : 7L * 24L;
            OffsetDateTime since = nowUtc.minus(hours, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS).atOffset(ZoneOffset.UTC);
            Condition condition = TELEMETRY_HOURLY_VITALS.HOUR_TS.ge(since);
            if (routeFilter != null) {
                condition = condition.and(TELEMETRY_HOURLY_VITALS.ROUTE.eq(routeFilter.path()));
            }
            if (deviceFilter != null) {
                condition = condition.and(TELEMETRY_HOURLY_VITALS.DEVICE_CLASS.eq(deviceFilter.wireName()));
            }
            List<Record6<OffsetDateTime, String, String, String, Integer, Long>> rows = dsl.select(
                            TELEMETRY_HOURLY_VITALS.HOUR_TS,
                            TELEMETRY_HOURLY_VITALS.ROUTE,
                            TELEMETRY_HOURLY_VITALS.METRIC_NAME,
                            TELEMETRY_HOURLY_VITALS.DEVICE_CLASS,
                            TELEMETRY_HOURLY_VITALS.BUCKET_INDEX,
                            TELEMETRY_HOURLY_VITALS.SAMPLE_COUNT
                    )
                    .from(TELEMETRY_HOURLY_VITALS)
                    .where(condition)
                    .fetch();
            List<VitalRow> result = new ArrayList<>(rows.size());
            for (Record6<OffsetDateTime, String, String, String, Integer, Long> row : rows) {
                result.add(new VitalRow(
                        row.value1().toInstant(),
                        row.value2(),
                        row.value3(),
                        row.value4(),
                        row.value5(),
                        row.value6()
                ));
            }
            return result;
        }
        LocalDate sinceDay = resolveSinceDay(range, nowUtc);
        Condition condition = TELEMETRY_DAILY_VITALS.DAY.ge(sinceDay);
        if (routeFilter != null) {
            condition = condition.and(TELEMETRY_DAILY_VITALS.ROUTE.eq(routeFilter.path()));
        }
        if (deviceFilter != null) {
            condition = condition.and(TELEMETRY_DAILY_VITALS.DEVICE_CLASS.eq(deviceFilter.wireName()));
        }
        List<Record6<LocalDate, String, String, String, Integer, Long>> rows = dsl.select(
                        TELEMETRY_DAILY_VITALS.DAY,
                        TELEMETRY_DAILY_VITALS.ROUTE,
                        TELEMETRY_DAILY_VITALS.METRIC_NAME,
                        TELEMETRY_DAILY_VITALS.DEVICE_CLASS,
                        TELEMETRY_DAILY_VITALS.BUCKET_INDEX,
                        TELEMETRY_DAILY_VITALS.SAMPLE_COUNT
                )
                .from(TELEMETRY_DAILY_VITALS)
                .where(condition)
                .fetch();
        List<VitalRow> result = new ArrayList<>(rows.size());
        for (Record6<LocalDate, String, String, String, Integer, Long> row : rows) {
            result.add(new VitalRow(
                    row.value1().atStartOfDay(ZoneOffset.UTC).toInstant(),
                    row.value2(),
                    row.value3(),
                    row.value4(),
                    row.value5(),
                    row.value6()
            ));
        }
        return result;
    }

    private static LocalDate resolveSinceDay(TelemetryRange range, Instant nowUtc) {
        LocalDate today = nowUtc.atZone(ZoneOffset.UTC).toLocalDate();
        return switch (range) {
            case H24, D7 -> today.minusDays(7);
            case D30 -> today.minusDays(30);
            case Y1 -> today.minusYears(1);
            case Y5 -> today.minusYears(5);
        };
    }

    private static Instant alignBucket(Instant bucketStart, TelemetryRange range) {
        if (range == TelemetryRange.H24 || range == TelemetryRange.D7) {
            return bucketStart.truncatedTo(ChronoUnit.HOURS);
        }
        LocalDate date = bucketStart.atZone(ZoneOffset.UTC).toLocalDate();
        if (range == TelemetryRange.D30) {
            return date.atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        if (range == TelemetryRange.Y1) {
            return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant();
        }
        return date.withDayOfMonth(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private static List<TelemetrySummary.VitalSummary> aggregateVitals(List<VitalRow> rows, TelemetryRange range) {
        Map<VitalGroupKey, VitalAccumulator> grouped = new LinkedHashMap<>();
        for (VitalRow row : rows) {
            VitalGroupKey key = new VitalGroupKey(row.route(), row.metricName(), row.deviceClass());
            VitalAccumulator acc = grouped.computeIfAbsent(key, ignored -> new VitalAccumulator());
            Instant aligned = alignBucket(row.bucketStart(), range);
            acc.add(aligned, row.bucketIndex(), row.count());
        }

        List<TelemetrySummary.VitalSummary> result = new ArrayList<>(grouped.size());
        for (Map.Entry<VitalGroupKey, VitalAccumulator> entry : grouped.entrySet()) {
            VitalGroupKey key = entry.getKey();
            VitalAccumulator acc = entry.getValue();
            VitalMetricName metric = VitalMetricName.fromWire(key.metricName());
            double p75 = computeP75(metric, acc.overallBuckets, acc.totalSamples);
            List<TelemetrySummary.VitalTrendPoint> trend = new ArrayList<>();
            for (Map.Entry<Instant, long[]> trendEntry : acc.trendBuckets.entrySet()) {
                long bucketSamples = 0L;
                for (long c : trendEntry.getValue()) {
                    bucketSamples += c;
                }
                double bucketP75 = computeP75(metric, trendEntry.getValue(), bucketSamples);
                trend.add(new TelemetrySummary.VitalTrendPoint(trendEntry.getKey(), bucketP75, bucketSamples));
            }
            result.add(new TelemetrySummary.VitalSummary(
                    key.route(),
                    key.metricName(),
                    key.deviceClass(),
                    acc.totalSamples,
                    p75,
                    metric.ratingFor(p75),
                    trend
            ));
        }
        result.sort(Comparator.comparing(TelemetrySummary.VitalSummary::route)
                .thenComparing(TelemetrySummary.VitalSummary::metricName)
                .thenComparing(TelemetrySummary.VitalSummary::deviceClass));
        return result;
    }

    private static double computeP75(VitalMetricName metric, long[] buckets, long totalSamples) {
        if (totalSamples <= 0L) {
            return 0.0;
        }
        long target = (long) Math.ceil(totalSamples * 0.75);
        long cumulative = 0L;
        for (int i = 0; i < buckets.length; i++) {
            cumulative += buckets[i];
            if (cumulative >= target) {
                return metric.representativeValueForBucket(i);
            }
        }
        return metric.representativeValueForBucket(buckets.length - 1);
    }

    private record EventRow(Instant bucketStart, String eventName, String dimensionKey, long count) {
    }

    private record VitalRow(
            Instant bucketStart,
            String route,
            String metricName,
            String deviceClass,
            int bucketIndex,
            long count
    ) {
    }

    private record VitalGroupKey(String route, String metricName, String deviceClass) {
    }

    private static final class VitalAccumulator {
        private final long[] overallBuckets = new long[16];
        private final TreeMap<Instant, long[]> trendBuckets = new TreeMap<>();
        private long totalSamples = 0L;

        private void add(Instant bucketStart, int bucketIndex, long count) {
            if (bucketIndex < 0 || bucketIndex >= 16 || count <= 0L) {
                return;
            }
            overallBuckets[bucketIndex] += count;
            totalSamples += count;
            long[] bucketArr = trendBuckets.computeIfAbsent(bucketStart, ignored -> new long[16]);
            bucketArr[bucketIndex] += count;
        }
    }

    private static final class MutableSeriesCounts {
        private long guideCtaClicks;
        private long guestActivations;
        private long signups;
        private long spinsCompleted;
        private long titleActions;

        private void add(String eventName, long count) {
            if (TelemetryEventName.GUIDE_CTA_CLICK.wireName().equals(eventName)) {
                guideCtaClicks += count;
            } else if (TelemetryEventName.GUEST_PASS_ACTIVATED.wireName().equals(eventName)) {
                guestActivations += count;
            } else if (TelemetryEventName.AUTH_SIGNUP_COMPLETED.wireName().equals(eventName)) {
                signups += count;
            } else if (TelemetryEventName.SPIN_COMPLETED.wireName().equals(eventName)) {
                spinsCompleted += count;
            } else if (TelemetryEventName.TITLE_ACTION.wireName().equals(eventName)) {
                titleActions += count;
            }
        }
    }
}
