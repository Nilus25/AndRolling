import { useCallback, useEffect, useMemo, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import type {
  TelemetryRange,
  TelemetrySummaryResponse,
  TelemetryTimeSeriesPoint,
  TelemetryVitalSummary,
} from '../types/api';
import { getErrorMessage, isAbortError } from '../utils/errors';

interface AdminTelemetryPanelProps {
  apiClient?: ApiClient;
}

const RANGES: TelemetryRange[] = ['24h', '7d', '30d', '1y', '5y'];

const ROUTES = [
  'all',
  '/',
  '/ca/',
  '/how-to-export-imdb-watchlist',
  '/ca/how-to-export-imdb-watchlist',
  '/help',
  '/ca/help',
  '/admin',
];

function formatVitalValue(metric: TelemetryVitalSummary['metricName'], value: number): string {
  if (metric === 'CLS') {
    return value.toFixed(3);
  }
  return `${Math.round(value)} ms`;
}

function formatBucketLabel(iso: string, range: TelemetryRange): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  if (range === '24h') {
    return date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  }
  if (range === '7d') {
    return date.toLocaleDateString([], { month: 'short', day: 'numeric', hour: '2-digit' });
  }
  if (range === '5y') {
    return date.toLocaleDateString([], { year: 'numeric', month: 'short' });
  }
  return date.toLocaleDateString([], { month: 'short', day: 'numeric' });
}

function VitalRatingBadge({ rating }: { rating: TelemetryVitalSummary['rating'] }) {
  const { t } = useI18n();
  if (rating === 'good') {
    return (
      <span className="rounded border border-[#39FF14]/60 bg-[#39FF14]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#39FF14]">
        {t('telemetry.rating.good')}
      </span>
    );
  }
  if (rating === 'needs_improvement') {
    return (
      <span className="rounded border border-[#FFE600]/60 bg-[#FFE600]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#FFE600]">
        {t('telemetry.rating.needsImprovement')}
      </span>
    );
  }
  return (
    <span className="rounded border border-[#FF2E54]/60 bg-[#FF2E54]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#FF2E54]">
      {t('telemetry.rating.poor')}
    </span>
  );
}

function TimeSeriesChart({
  points,
  range,
}: {
  points: TelemetryTimeSeriesPoint[];
  range: TelemetryRange;
}) {
  const { t } = useI18n();
  const [hoverIdx, setHoverIdx] = useState<number | null>(null);

  const width = 760;
  const height = 210;
  const padLeft = 36;
  const padRight = 14;
  const padTop = 14;
  const padBottom = 26;
  const plotW = width - padLeft - padRight;
  const plotH = height - padTop - padBottom;

  const maxVal = useMemo(() => {
    let max = 1;
    for (const p of points) {
      max = Math.max(
        max,
        p.spinsCompleted,
        p.guestActivations,
        p.guideCtaClicks,
        p.signups,
        p.titleActions,
      );
    }
    return max;
  }, [points]);

  if (points.length === 0) {
    return (
      <div className="flex h-44 items-center justify-center rounded border border-slate-800 bg-[#090118] text-xs text-slate-400">
        {t('telemetry.noData')}
      </div>
    );
  }

  const xFor = (i: number) =>
    points.length === 1 ? padLeft + plotW / 2 : padLeft + (i / (points.length - 1)) * plotW;
  const yFor = (val: number) => padTop + plotH - (val / maxVal) * plotH;

  const buildPath = (selector: (p: TelemetryTimeSeriesPoint) => number) =>
    points.map((p, i) => `${i === 0 ? 'M' : 'L'}${xFor(i).toFixed(1)},${yFor(selector(p)).toFixed(1)}`).join(' ');

  const hovered = hoverIdx !== null ? points[hoverIdx] : null;

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center gap-4 text-[11px] text-slate-300">
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2 w-2 rounded-full bg-[#39FF14]" /> Spins
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2 w-2 rounded-full bg-[#00E5FF]" /> Guest
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2 w-2 rounded-full bg-[#FFE600]" /> Guide CTA
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span className="h-2 w-2 rounded-full bg-[#FF1E8A]" /> IMDb / Seen
        </span>
        {hovered && (
          <span className="ml-auto font-mono text-[11px] text-cyan-300">
            {formatBucketLabel(hovered.bucketStart, range)} · Spins: {hovered.spinsCompleted} · Guest:{' '}
            {hovered.guestActivations} · CTA: {hovered.guideCtaClicks} · Actions: {hovered.titleActions}
          </span>
        )}
      </div>

      <svg
        viewBox={`0 0 ${width} ${height}`}
        className="w-full h-52 rounded border border-slate-800 bg-[#090118]"
        onMouseLeave={() => setHoverIdx(null)}
      >
        {[0, 0.25, 0.5, 0.75, 1].map((frac) => {
          const y = padTop + plotH * (1 - frac);
          const tickVal = Math.round(maxVal * frac);
          return (
            <g key={frac}>
              <line x1={padLeft} y1={y} x2={width - padRight} y2={y} stroke="#1e293b" strokeWidth="1" />
              <text x={padLeft - 6} y={y + 3} textAnchor="end" fill="#64748b" fontSize="10">
                {tickVal}
              </text>
            </g>
          );
        })}

        <path d={buildPath((p) => p.guideCtaClicks)} fill="none" stroke="#FFE600" strokeWidth="2" />
        <path d={buildPath((p) => p.guestActivations)} fill="none" stroke="#00E5FF" strokeWidth="2" />
        <path d={buildPath((p) => p.titleActions)} fill="none" stroke="#FF1E8A" strokeWidth="2" />
        <path d={buildPath((p) => p.spinsCompleted)} fill="none" stroke="#39FF14" strokeWidth="2.5" />

        {hoverIdx !== null && (
          <line
            x1={xFor(hoverIdx)}
            y1={padTop}
            x2={xFor(hoverIdx)}
            y2={padTop + plotH}
            stroke="#38bdf8"
            strokeWidth="1"
            strokeDasharray="3 3"
          />
        )}

        {points.map((p, i) => (
          <g key={p.bucketStart}>
            {(i === 0 || i === points.length - 1 || i === Math.floor(points.length / 2)) && (
              <text x={xFor(i)} y={height - 6} textAnchor="middle" fill="#64748b" fontSize="10">
                {formatBucketLabel(p.bucketStart, range)}
              </text>
            )}
            <rect
              x={xFor(i) - Math.max(8, plotW / Math.max(points.length, 1) / 2)}
              y={padTop}
              width={Math.max(16, plotW / Math.max(points.length, 1))}
              height={plotH}
              fill="transparent"
              onMouseEnter={() => setHoverIdx(i)}
            />
          </g>
        ))}
      </svg>
    </div>
  );
}

function VitalSparkline({ vital }: { vital: TelemetryVitalSummary }) {
  const points = vital.trend;
  if (points.length < 2) return null;
  const maxVal = Math.max(...points.map((p) => p.p75Value), 1);
  const w = 120;
  const h = 28;
  const path = points
    .map((p, i) => {
      const x = (i / (points.length - 1)) * w;
      const y = h - (p.p75Value / maxVal) * (h - 4) - 2;
      return `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`;
    })
    .join(' ');
  const stroke =
    vital.rating === 'good' ? '#39FF14' : vital.rating === 'needs_improvement' ? '#FFE600' : '#FF2E54';

  return (
    <svg viewBox={`0 0 ${w} ${h}`} className="h-7 w-28 shrink-0" aria-hidden="true">
      <path d={path} fill="none" stroke={stroke} strokeWidth="2" />
    </svg>
  );
}

export function AdminTelemetryPanel({ apiClient = api }: AdminTelemetryPanelProps) {
  const { t } = useI18n();
  const [range, setRange] = useState<TelemetryRange>('7d');
  const [route, setRoute] = useState<string>('all');
  const [device, setDevice] = useState<string>('all');
  const [summary, setSummary] = useState<TelemetrySummaryResponse | null>(null);
  const [settledKey, setSettledKey] = useState<string | null>(null);
  const [manualLoading, setManualLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const queryKey = `${range}\u0000${route}\u0000${device}`;

  const loadSummary = useCallback(
    async (signal?: AbortSignal) => {
      setManualLoading(true);
      setError(null);
      try {
        const res = await apiClient.getAdminTelemetrySummary(range, route, device, signal);
        if (!signal?.aborted) {
          setSummary(res);
          setSettledKey(queryKey);
        }
      } catch (err: unknown) {
        if (!isAbortError(err)) {
          setError(getErrorMessage(err));
          setSettledKey(queryKey);
        }
      } finally {
        if (!signal?.aborted) {
          setManualLoading(false);
        }
      }
    },
    [apiClient, device, queryKey, range, route],
  );

  useEffect(() => {
    const controller = new AbortController();
    apiClient
      .getAdminTelemetrySummary(range, route, device, controller.signal)
      .then((res) => {
        if (controller.signal.aborted) return;
        setSummary(res);
        setError(null);
        setSettledKey(queryKey);
      })
      .catch((err: unknown) => {
        if (!isAbortError(err) && !controller.signal.aborted) {
          setError(getErrorMessage(err));
          setSettledKey(queryKey);
        }
      });
    return () => controller.abort();
  }, [apiClient, device, queryKey, range, route]);

  const loading = manualLoading || settledKey !== queryKey;

  const totals = summary?.eventTotals ?? {};
  const guideClicks = totals.guide_cta_click ?? 0;
  const landingEntries = totals.landing_entry ?? 0;
  const guestActivations = totals.guest_pass_activated ?? 0;
  const signups = totals.auth_signup_completed ?? 0;
  const watchlistsLoaded = totals.watchlist_loaded ?? 0;
  const spinsCompleted = totals.spin_completed ?? 0;
  const titleActions = totals.title_action ?? 0;
  const spinToOutcomePct = spinsCompleted > 0 ? Math.round((titleActions / spinsCompleted) * 100) : 0;

  const funnelSteps = [
    { label: 'Guide CTA Clicks', count: guideClicks, color: '#FFE600' },
    { label: 'Landing Entries', count: landingEntries, color: '#00E5FF' },
    { label: 'Guest / Sign-ups', count: guestActivations + signups, color: '#39FF14' },
    { label: 'Watchlists Loaded', count: watchlistsLoaded, color: '#D946EF' },
    { label: 'Spins Completed', count: spinsCompleted, color: '#39FF14' },
    { label: 'IMDb Click / Mark Seen', count: titleActions, color: '#FF1E8A' },
  ];
  const funnelMax = Math.max(1, ...funnelSteps.map((s) => s.count));

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded border border-slate-700 bg-slate-900/70 p-3">
        <div>
          <h2 className="text-sm font-bold text-[#00E5FF]">{t('telemetry.title')}</h2>
          <p className="text-xs text-slate-400">{t('telemetry.subtitle')}</p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex rounded border border-slate-700 bg-[#090118] p-0.5">
            {RANGES.map((r) => (
              <button
                key={r}
                type="button"
                onClick={() => setRange(r)}
                className={`rounded px-2.5 py-1 text-xs font-semibold transition ${
                  range === r
                    ? 'bg-[#00E5FF] text-[#090118]'
                    : 'text-slate-300 hover:text-white'
                }`}
              >
                {r}
              </button>
            ))}
          </div>

          <select
            aria-label={t('telemetry.routeFilter')}
            value={route}
            onChange={(e) => setRoute(e.target.value)}
            className="rounded border border-slate-700 bg-[#090118] px-2.5 py-1 text-xs text-slate-200"
          >
            {ROUTES.map((r) => (
              <option key={r} value={r}>
                {r === 'all' ? t('telemetry.allRoutes') : r}
              </option>
            ))}
          </select>

          <select
            aria-label={t('telemetry.deviceFilter')}
            value={device}
            onChange={(e) => setDevice(e.target.value)}
            className="rounded border border-slate-700 bg-[#090118] px-2.5 py-1 text-xs text-slate-200"
          >
            <option value="all">{t('telemetry.allDevices')}</option>
            <option value="mobile">{t('telemetry.mobile')}</option>
            <option value="desktop">{t('telemetry.desktop')}</option>
          </select>

          <button
            type="button"
            onClick={() => void loadSummary()}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded border border-cyan-500/50 bg-[#090118] px-2.5 py-1 text-xs font-medium text-cyan-300 hover:border-cyan-400 disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} aria-hidden="true" />
            <span>{t('telemetry.refresh')}</span>
          </button>
        </div>
      </div>

      {error && (
        <div className="rounded border border-red-500/60 bg-red-950/40 px-3 py-2 text-xs text-red-200">
          {error}
        </div>
      )}

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
        {[
          { label: t('telemetry.kpi.guideClicks'), value: guideClicks, accent: 'text-[#FFE600]' },
          { label: t('telemetry.kpi.guestActivations'), value: guestActivations, accent: 'text-[#00E5FF]' },
          { label: t('telemetry.kpi.signups'), value: signups, accent: 'text-[#D946EF]' },
          { label: t('telemetry.kpi.spinsCompleted'), value: spinsCompleted, accent: 'text-[#39FF14]' },
          { label: t('telemetry.kpi.spinToOutcome'), value: `${spinToOutcomePct}%`, accent: 'text-[#FF1E8A]' },
        ].map((card) => (
          <div key={card.label} className="rounded border border-slate-700 bg-slate-900/60 p-3">
            <div className="text-[11px] uppercase tracking-wider text-slate-400">{card.label}</div>
            <div className={`mt-1 text-2xl font-bold font-mono ${card.accent}`}>{card.value}</div>
          </div>
        ))}
      </div>

      <section className="rounded border border-slate-700 bg-slate-900/60 p-4 space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-300">
            {t('telemetry.panel.timeSeries')}
          </h3>
          <span className="font-mono text-[11px] text-slate-400">
            bucket: {summary?.bucketResolution ?? '1h'}
          </span>
        </div>
        <TimeSeriesChart points={summary?.timeSeries ?? []} range={range} />
      </section>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <section className="rounded border border-slate-700 bg-slate-900/60 p-4 space-y-3">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-300">
            {t('telemetry.panel.funnel')}
          </h3>
          <div className="space-y-2.5">
            {funnelSteps.map((step) => {
              const widthPct = Math.max(2, Math.round((step.count / funnelMax) * 100));
              return (
                <div key={step.label} className="space-y-1">
                  <div className="flex justify-between text-xs">
                    <span className="text-slate-200">{step.label}</span>
                    <span className="font-mono font-bold text-white">{step.count}</span>
                  </div>
                  <div className="h-2.5 w-full rounded bg-[#090118] overflow-hidden">
                    <div
                      className="h-full rounded transition-all"
                      style={{ width: `${widthPct}%`, backgroundColor: step.color }}
                    />
                  </div>
                </div>
              );
            })}
          </div>
        </section>

        <section className="rounded border border-slate-700 bg-slate-900/60 p-4 space-y-3">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-300">
            {t('telemetry.panel.vitals')}
          </h3>
          {!summary || summary.vitals.length === 0 ? (
            <div className="flex h-40 items-center justify-center rounded border border-slate-800 bg-[#090118] text-xs text-slate-400">
              {t('telemetry.noData')}
            </div>
          ) : (
            <div className="scrollbar-none space-y-2 max-h-72 overflow-y-auto pr-1">
              {summary.vitals.map((v) => (
                <div
                  key={`${v.route}-${v.metricName}-${v.deviceClass}`}
                  className="flex items-center justify-between gap-3 rounded border border-slate-800 bg-[#090118] px-3 py-2"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-xs font-bold text-[#00E5FF]">{v.metricName}</span>
                      <span className="truncate text-xs text-slate-200">{v.route}</span>
                      <span className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] text-slate-300">
                        {v.deviceClass}
                      </span>
                    </div>
                    <div className="mt-0.5 text-[11px] text-slate-400">
                      {v.sampleCount} {t('telemetry.samples')}
                    </div>
                  </div>
                  <VitalSparkline vital={v} />
                  <div className="flex flex-col items-end gap-1 shrink-0">
                    <span className="font-mono text-sm font-bold text-white">
                      {formatVitalValue(v.metricName, v.p75Value)}
                    </span>
                    <VitalRatingBadge rating={v.rating} />
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>

      {summary && summary.eventBreakdowns.length > 0 && (
        <section className="rounded border border-slate-700 bg-slate-900/60 p-4 space-y-3">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-300">
            {t('telemetry.panel.breakdowns')}
          </h3>
          <div className="scrollbar-none overflow-x-auto max-h-64 overflow-y-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-700 text-slate-400">
                <tr>
                  <th className="py-1.5 pr-3">Event</th>
                  <th className="py-1.5 pr-3">Dimensions</th>
                  <th className="py-1.5 text-right">Count</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800">
                {summary.eventBreakdowns.map((b) => (
                  <tr key={`${b.eventName}-${b.dimensionKey}`}>
                    <td className="py-1.5 pr-3 font-mono text-cyan-300">{b.eventName}</td>
                    <td className="py-1.5 pr-3 font-mono text-slate-300">{b.dimensionKey}</td>
                    <td className="py-1.5 text-right font-mono font-bold text-white">{b.count}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </div>
  );
}
