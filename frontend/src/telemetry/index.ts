import { BeaconTelemetryAdapter } from './BeaconTelemetryAdapter';
import { NoopTelemetryAdapter } from './NoopTelemetryAdapter';
import type { TelemetryPort } from './TelemetryPort';

export type {
  DeviceClass,
  TelemetryEventName,
  TelemetryPort,
  TelemetryRoute,
  TelemetryVitalPayload,
  VitalMetricName,
} from './TelemetryPort';

export function isTelemetryOptedOut(): boolean {
  if (typeof navigator === 'undefined') {
    return true;
  }
  const nav = navigator as Navigator & { globalPrivacyControl?: boolean };
  if (nav.doNotTrack === '1' || nav.globalPrivacyControl === true) {
    return true;
  }
  return false;
}

export function createTelemetryClient(): TelemetryPort {
  if (typeof window === 'undefined' || import.meta.env.MODE === 'test' || isTelemetryOptedOut()) {
    return new NoopTelemetryAdapter();
  }
  return new BeaconTelemetryAdapter();
}

export const telemetry: TelemetryPort = createTelemetryClient();

export function rowCountBucket(count: number): '1-50' | '51-250' | '251-1000' | '1000+' {
  if (count <= 50) return '1-50';
  if (count <= 250) return '51-250';
  if (count <= 1000) return '251-1000';
  return '1000+';
}
