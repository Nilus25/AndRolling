import type { TelemetryEventName, TelemetryPort, TelemetryVitalPayload } from './TelemetryPort';

export class NoopTelemetryAdapter implements TelemetryPort {
  trackEvent(_eventName: TelemetryEventName, _properties?: Record<string, string>): void {}

  trackVital(_sample: TelemetryVitalPayload): void {}
}
