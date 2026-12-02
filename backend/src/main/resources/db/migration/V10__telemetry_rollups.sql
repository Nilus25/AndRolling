CREATE TABLE telemetry_hourly_events (
    hour_ts TIMESTAMPTZ NOT NULL,
    event_name VARCHAR(64) NOT NULL,
    dimension_key VARCHAR(128) NOT NULL,
    event_count BIGINT NOT NULL DEFAULT 0 CHECK (event_count >= 0),
    PRIMARY KEY (hour_ts, event_name, dimension_key)
);

CREATE INDEX idx_telemetry_hourly_events_ts ON telemetry_hourly_events (hour_ts);

CREATE TABLE telemetry_daily_events (
    day DATE NOT NULL,
    event_name VARCHAR(64) NOT NULL,
    dimension_key VARCHAR(128) NOT NULL,
    event_count BIGINT NOT NULL DEFAULT 0 CHECK (event_count >= 0),
    PRIMARY KEY (day, event_name, dimension_key)
);

CREATE INDEX idx_telemetry_daily_events_day ON telemetry_daily_events (day);

CREATE TABLE telemetry_hourly_vitals (
    hour_ts TIMESTAMPTZ NOT NULL,
    route VARCHAR(64) NOT NULL,
    metric_name VARCHAR(16) NOT NULL,
    device_class VARCHAR(16) NOT NULL,
    bucket_index INT NOT NULL CHECK (bucket_index >= 0 AND bucket_index <= 15),
    sample_count BIGINT NOT NULL DEFAULT 0 CHECK (sample_count >= 0),
    PRIMARY KEY (hour_ts, route, metric_name, device_class, bucket_index)
);

CREATE INDEX idx_telemetry_hourly_vitals_ts ON telemetry_hourly_vitals (hour_ts);

CREATE TABLE telemetry_daily_vitals (
    day DATE NOT NULL,
    route VARCHAR(64) NOT NULL,
    metric_name VARCHAR(16) NOT NULL,
    device_class VARCHAR(16) NOT NULL,
    bucket_index INT NOT NULL CHECK (bucket_index >= 0 AND bucket_index <= 15),
    sample_count BIGINT NOT NULL DEFAULT 0 CHECK (sample_count >= 0),
    PRIMARY KEY (day, route, metric_name, device_class, bucket_index)
);

CREATE INDEX idx_telemetry_daily_vitals_day ON telemetry_daily_vitals (day);
