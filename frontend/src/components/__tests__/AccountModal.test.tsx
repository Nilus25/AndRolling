import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n';
import type { AccountImportReportResponse } from '../../types/api';
import { AccountModal } from '../AccountModal';

function makeReport(overrides: Partial<AccountImportReportResponse> = {}): AccountImportReportResponse {
  return {
    dryRun: true,
    overwriteConflicts: false,
    preferencesWillUpdate: true,
    streamingSubscriptionsToAdd: 2,
    watchlistsToCreate: 1,
    watchlistsToMerge: 1,
    watchlistsToOverwrite: 0,
    watchStatusToAdd: 4,
    watchStatusToUpdate: 1,
    ratingsToAdd: 3,
    ratingsToUpdate: 0,
    reviewsToAdd: 2,
    reviewsSkippedAsDuplicate: 1,
    subscriptionsToAdd: 1,
    pinsToAdd: 1,
    pinsSkippedDueToLimit: 0,
    tagVotesToApply: 2,
    unresolvedTitles: [],
    ...overrides,
  };
}

describe('AccountModal backup and import launcher', () => {
  it('downloads JSON backup and triggers unified import modal callback', async () => {
    const fetchUserExport = vi.fn().mockResolvedValue({
      blob: new Blob(['{"schemaVersion":2}'], { type: 'application/json' }),
      filename: 'androlling-backup-2026-12-10.json',
    });
    const onOpenImport = vi.fn();

    const originalCreateObjectUrl = URL.createObjectURL;
    const originalRevokeObjectUrl = URL.revokeObjectURL;
    URL.createObjectURL = vi.fn(() => 'blob:mock-backup');
    URL.revokeObjectURL = vi.fn();

    try {
      const apiMock = {
        getWatchProviders: vi.fn().mockResolvedValue([]),
        fetchUserExport,
        previewAccountImport: vi.fn().mockResolvedValue(makeReport()),
      } as unknown as ApiClient;

      render(
        <I18nProvider>
          <AccountModal
            username="alice"
            queryFlavor="NETFLIX_AND_CHILL"
            watchRegion="ES"
            subscriptions={[]}
            onFlavorUpdated={vi.fn()}
            onOpenImport={onOpenImport}
            onClose={vi.fn()}
            apiClient={apiMock}
          />
        </I18nProvider>,
      );

      fireEvent.click(screen.getByRole('button', { name: /download json backup/i }));
      await waitFor(() => {
        expect(fetchUserExport).toHaveBeenCalledTimes(1);
      });
      expect(await screen.findByText(/backup downloaded/i)).toBeInTheDocument();

      fireEvent.click(
        screen.getByRole('button', { name: /import data \(letterboxd, imdb, and\.\.\. rolling!\)/i }),
      );
      expect(onOpenImport).toHaveBeenCalledTimes(1);
    } finally {
      URL.createObjectURL = originalCreateObjectUrl;
      URL.revokeObjectURL = originalRevokeObjectUrl;
    }
  });
});
