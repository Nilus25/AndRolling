import { apiUrl } from '../api/config';
import type { TelemetryEventName, TelemetryPort, TelemetryVitalPayload } from './TelemetryPort';

export class BeaconTelemetryAdapter implements TelemetryPort {
  trackEvent(eventName: TelemetryEventName, properties?: Record<string, string>): void {
    this.send(apiUrl('/api/telemetry/events'), {
      eventName,
      properties: properties ?? {},
    });
  }

  trackVital(sample: TelemetryVitalPayload): void {
    this.send(apiUrl('/api/telemetry/vitals'), sample);
  }

  private send(url: string, body: unknown): void {
    try {
      const json = JSON.stringify(body);
      if (typeof navigator !== 'undefined' && typeof navigator.sendBeacon === 'function') {
        const blob = new Blob([json], { type: 'application/json' });
        if (navigator.sendBeacon(url, blob)) {
          return;
        }
      }
      if (typeof fetch === 'function') {
        void fetch(url, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: json,
          keepalive: true,
          credentials: 'omit',
        }).catch(() => {});
      }
    } catch {
      // Telemetry failures must never disrupt the user experience.
    }
  }
}
