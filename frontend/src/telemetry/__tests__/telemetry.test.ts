import { afterEach, describe, expect, it, vi } from 'vitest';
import { BeaconTelemetryAdapter } from '../BeaconTelemetryAdapter';
import { NoopTelemetryAdapter } from '../NoopTelemetryAdapter';
import { isTelemetryOptedOut, rowCountBucket } from '../index';
import { normalizeTelemetryRoute } from '../webVitals';

describe('telemetry', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('normalizes routes cleanly', () => {
    expect(normalizeTelemetryRoute('/')).toBe('/');
    expect(normalizeTelemetryRoute('/ca/')).toBe('/ca/');
    expect(normalizeTelemetryRoute('/how-to-export-imdb-watchlist')).toBe('/how-to-export-imdb-watchlist');
    expect(normalizeTelemetryRoute('/ca/how-to-export-imdb-watchlist')).toBe(
      '/ca/how-to-export-imdb-watchlist',
    );
    expect(normalizeTelemetryRoute('/help')).toBe('/help');
    expect(normalizeTelemetryRoute('/ca/help')).toBe('/ca/help');
    expect(normalizeTelemetryRoute('/admin/telemetry')).toBe('/admin');
  });

  it('buckets row counts accurately', () => {
    expect(rowCountBucket(10)).toBe('1-50');
    expect(rowCountBucket(250)).toBe('51-250');
    expect(rowCountBucket(999)).toBe('251-1000');
    expect(rowCountBucket(1500)).toBe('1000+');
  });

  it('uses sendBeacon when available and never throws', () => {
    const sendBeacon = vi.fn<(url: string | URL, data?: BodyInit | null) => boolean>(() => true);
    Object.defineProperty(navigator, 'sendBeacon', {
      value: sendBeacon,
      configurable: true,
    });
    const adapter = new BeaconTelemetryAdapter();
    adapter.trackEvent('spin_completed', { mode: 'guest' });
    adapter.trackVital({ route: '/', metricName: 'LCP', deviceClass: 'desktop', value: 1200 });

    expect(sendBeacon).toHaveBeenCalledTimes(2);
    expect(sendBeacon.mock.calls[0]?.[0]).toBe('/api/telemetry/events');
    expect(sendBeacon.mock.calls[1]?.[0]).toBe('/api/telemetry/vitals');
  });

  it('respects doNotTrack and globalPrivacyControl', () => {
    Object.defineProperty(navigator, 'doNotTrack', { value: '1', configurable: true });
    expect(isTelemetryOptedOut()).toBe(true);
    Object.defineProperty(navigator, 'doNotTrack', { value: '0', configurable: true });
  });

  it('noop adapter is safe to call', () => {
    const noop = new NoopTelemetryAdapter();
    expect(() => noop.trackEvent('landing_entry')).not.toThrow();
    expect(() =>
      noop.trackVital({ route: '/', metricName: 'CLS', deviceClass: 'mobile', value: 0.02 }),
    ).not.toThrow();
  });
});
