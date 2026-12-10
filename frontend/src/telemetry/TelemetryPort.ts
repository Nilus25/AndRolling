export type TelemetryEventName =
  | 'guide_cta_click'
  | 'landing_entry'
  | 'guest_pass_activated'
  | 'auth_signup_completed'
  | 'auth_login_completed'
  | 'watchlist_loaded'
  | 'watchlist_csv_imported'
  | 'filter_applied'
  | 'spin_started'
  | 'spin_completed'
  | 'title_action';

export type VitalMetricName = 'LCP' | 'INP' | 'CLS' | 'FCP' | 'TTFB';

export type TelemetryRoute =
  | '/'
  | '/ca/'
  | '/how-to-export-imdb-watchlist'
  | '/ca/how-to-export-imdb-watchlist'
  | '/help'
  | '/ca/help'
  | '/title'
  | '/ca/title'
  | '/watchlist'
  | '/ca/watchlist'
  | '/browse'
  | '/ca/browse'
  | '/admin';

export type DeviceClass = 'mobile' | 'desktop';

export interface TelemetryVitalPayload {
  route: TelemetryRoute;
  metricName: VitalMetricName;
  deviceClass: DeviceClass;
  value: number;
}

export interface TelemetryPort {
  trackEvent(eventName: TelemetryEventName, properties?: Record<string, string>): void;
  trackVital(sample: TelemetryVitalPayload): void;
}
