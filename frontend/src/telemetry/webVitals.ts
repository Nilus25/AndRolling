import { onCLS, onFCP, onINP, onLCP, onTTFB, type Metric } from 'web-vitals';
import type { DeviceClass, TelemetryPort, TelemetryRoute, VitalMetricName } from './TelemetryPort';

export function normalizeTelemetryRoute(pathname: string): TelemetryRoute {
  if (pathname.startsWith('/admin')) {
    return '/admin';
  }
  if (pathname.startsWith('/ca/how-to-export-imdb-watchlist')) {
    return '/ca/how-to-export-imdb-watchlist';
  }
  if (pathname.startsWith('/how-to-export-imdb-watchlist')) {
    return '/how-to-export-imdb-watchlist';
  }
  if (pathname.startsWith('/ca/help')) {
    return '/ca/help';
  }
  if (pathname.startsWith('/help')) {
    return '/help';
  }
  if (pathname.startsWith('/ca/title/') || pathname === '/ca/title') {
    return '/ca/title';
  }
  if (pathname.startsWith('/title/') || pathname === '/title') {
    return '/title';
  }
  if (pathname.startsWith('/ca/watchlist/') || pathname === '/ca/watchlist') {
    return '/ca/watchlist';
  }
  if (pathname.startsWith('/watchlist/') || pathname === '/watchlist') {
    return '/watchlist';
  }
  if (pathname.startsWith('/ca/browse')) {
    return '/ca/browse';
  }
  if (pathname.startsWith('/browse')) {
    return '/browse';
  }
  if (pathname === '/ca' || pathname.startsWith('/ca/')) {
    return '/ca/';
  }
  return '/';
}

export function detectDeviceClass(): DeviceClass {
  if (typeof window !== 'undefined' && window.innerWidth < 768) {
    return 'mobile';
  }
  return 'desktop';
}

export function initWebVitals(client: TelemetryPort): void {
  if (typeof window === 'undefined') {
    return;
  }
  const route = normalizeTelemetryRoute(window.location.pathname);
  const deviceClass = detectDeviceClass();

  const report = (metricName: VitalMetricName) => (metric: Metric) => {
    client.trackVital({
      route,
      metricName,
      deviceClass,
      value: metric.value,
    });
  };

  onLCP(report('LCP'));
  onINP(report('INP'));
  onCLS(report('CLS'));
  onFCP(report('FCP'));
  onTTFB(report('TTFB'));
}
