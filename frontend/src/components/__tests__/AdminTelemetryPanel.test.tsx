import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n/I18nContext';
import type { TelemetrySummaryResponse } from '../../types/api';
import { AdminTelemetryPanel } from '../AdminTelemetryPanel';

function mockSummary(range: TelemetrySummaryResponse['range'] = '7d'): TelemetrySummaryResponse {
  return {
    range,
    bucketResolution: range === '24h' || range === '7d' ? '1h' : '1d',
    eventTotals: {
      guide_cta_click: 12,
      landing_entry: 30,
      guest_pass_activated: 18,
      auth_signup_completed: 4,
      watchlist_loaded: 20,
      spin_completed: 45,
      title_action: 9,
    },
    eventBreakdowns: [
      { eventName: 'guide_cta_click', dimensionKey: 'cta=guide-hero-guest&locale=en', count: 12 },
    ],
    timeSeries: [
      {
        bucketStart: '2026-12-02T10:00:00Z',
        guideCtaClicks: 5,
        guestActivations: 8,
        signups: 2,
        spinsCompleted: 20,
        titleActions: 4,
      },
      {
        bucketStart: '2026-12-02T11:00:00Z',
        guideCtaClicks: 7,
        guestActivations: 10,
        signups: 2,
        spinsCompleted: 25,
        titleActions: 5,
      },
    ],
    vitals: [
      {
        route: '/',
        metricName: 'LCP',
        deviceClass: 'desktop',
        sampleCount: 22,
        p75Value: 1500,
        rating: 'good',
        trend: [
          { bucketStart: '2026-12-02T10:00:00Z', p75Value: 1400, sampleCount: 10 },
          { bucketStart: '2026-12-02T11:00:00Z', p75Value: 1500, sampleCount: 12 },
        ],
      },
    ],
  };
}

describe('AdminTelemetryPanel', () => {
  it('renders Grafana-style KPIs, funnel, vitals, and switches time ranges', async () => {
    const getAdminTelemetrySummary = vi.fn(async (range) => mockSummary(range));
    const mockClient = {
      getAdminTelemetrySummary,
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <AdminTelemetryPanel apiClient={mockClient} />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(screen.getAllByText('45').length).toBeGreaterThan(0);
    });
    expect(screen.getByText('1500 ms')).toBeInTheDocument();
    expect(screen.getByText('cta=guide-hero-guest&locale=en')).toBeInTheDocument();

    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: '5y' }));
    await waitFor(() => {
      expect(getAdminTelemetrySummary).toHaveBeenCalledWith('5y', 'all', 'all', expect.any(AbortSignal));
    });
  });
});
