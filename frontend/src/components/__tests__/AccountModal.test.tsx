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

describe('AccountModal backup and restore', () => {
  it('downloads backup and previews, toggles overwrite, and confirms restore', async () => {
    const mergePreview = makeReport();
    const overwritePreview = makeReport({
      overwriteConflicts: true,
      watchlistsToMerge: 0,
      watchlistsToOverwrite: 1,
      ratingsToUpdate: 2,
    });
    const finalReport = makeReport({
      dryRun: false,
      overwriteConflicts: true,
      watchlistsToMerge: 0,
      watchlistsToOverwrite: 1,
      ratingsToUpdate: 2,
    });

    const previewAccountImport = vi
      .fn()
      .mockResolvedValueOnce(mergePreview)
      .mockResolvedValueOnce(overwritePreview);
    const importAccountBackup = vi.fn().mockResolvedValueOnce(finalReport);
    const fetchUserExport = vi.fn().mockResolvedValue({
      blob: new Blob(['{"schemaVersion":2}'], { type: 'application/json' }),
      filename: 'androlling-backup-2026-12-10.json',
    });
    const onAccountRestored = vi.fn().mockResolvedValue(undefined);

    const originalCreateObjectUrl = URL.createObjectURL;
    const originalRevokeObjectUrl = URL.revokeObjectURL;
    URL.createObjectURL = vi.fn(() => 'blob:mock-backup');
    URL.revokeObjectURL = vi.fn();

    try {
      const apiMock = {
        getWatchProviders: vi.fn().mockResolvedValue([]),
        fetchUserExport,
        previewAccountImport,
        importAccountBackup,
      } as unknown as ApiClient;

      render(
        <I18nProvider>
          <AccountModal
            username="alice"
            queryFlavor="NETFLIX_AND_CHILL"
            watchRegion="ES"
            subscriptions={[]}
            onFlavorUpdated={vi.fn()}
            onAccountRestored={onAccountRestored}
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

      const fileInput = screen.getByLabelText(/restore from json backup/i) as HTMLInputElement;
      const backupFile = new File(['{"schemaVersion":2}'], 'backup.json', { type: 'application/json' });
      fireEvent.change(fileInput, { target: { files: [backupFile] } });

      await waitFor(() => {
        expect(previewAccountImport).toHaveBeenCalledWith(backupFile, false);
      });
      expect(await screen.findByText(/backup restore preview/i)).toBeInTheDocument();
      expect(screen.getByText(/Watchlists: 1 new, 1 merged, 0 overwritten/i)).toBeInTheDocument();

      const overwriteCheckbox = screen.getByRole('checkbox', {
        name: /overwrite conflicting watchlists, ratings, and preferences/i,
      });
      fireEvent.click(overwriteCheckbox);

      await waitFor(() => {
        expect(previewAccountImport).toHaveBeenLastCalledWith(backupFile, true);
      });
      expect(await screen.findByText(/Watchlists: 1 new, 0 merged, 1 overwritten/i)).toBeInTheDocument();

      fireEvent.click(screen.getByRole('button', { name: /confirm restore/i }));

      await waitFor(() => {
        expect(importAccountBackup).toHaveBeenCalledWith(backupFile, true);
      });
      await waitFor(() => {
        expect(onAccountRestored).toHaveBeenCalledTimes(1);
      });
      expect(await screen.findByText(/account backup restored/i)).toBeInTheDocument();
    } finally {
      URL.createObjectURL = originalCreateObjectUrl;
      URL.revokeObjectURL = originalRevokeObjectUrl;
    }
  });

  it('previews, toggles overwrite, and imports an IMDb ratings CSV', async () => {
    const previewImdbRatingsImport = vi
      .fn()
      .mockResolvedValueOnce({
        dryRun: true,
        overwriteConflicts: false,
        totalRows: 5,
        matchedInCatalog: 4,
        newlyCatalogedCount: 0,
        needsExternalLookup: 1,
        watchStatusToAdd: 3,
        ratingsToAdd: 3,
        ratingsToUpdate: 0,
        reviewsToAdd: 3,
        reviewsSkippedAsDuplicate: 0,
        skippedItems: [],
      })
      .mockResolvedValueOnce({
        dryRun: true,
        overwriteConflicts: true,
        totalRows: 5,
        matchedInCatalog: 4,
        newlyCatalogedCount: 0,
        needsExternalLookup: 1,
        watchStatusToAdd: 3,
        ratingsToAdd: 3,
        ratingsToUpdate: 1,
        reviewsToAdd: 3,
        reviewsSkippedAsDuplicate: 0,
        skippedItems: [],
      });
    const importImdbRatings = vi.fn().mockResolvedValueOnce({
      dryRun: false,
      overwriteConflicts: true,
      totalRows: 5,
      matchedInCatalog: 4,
      newlyCatalogedCount: 1,
      needsExternalLookup: 0,
      watchStatusToAdd: 3,
      ratingsToAdd: 3,
      ratingsToUpdate: 1,
      reviewsToAdd: 3,
      reviewsSkippedAsDuplicate: 0,
      skippedItems: [],
    });
    const onAccountRestored = vi.fn().mockResolvedValue(undefined);

    const apiMock = {
      getWatchProviders: vi.fn().mockResolvedValue([]),
      previewImdbRatingsImport,
      importImdbRatings,
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <AccountModal
          username="alice"
          queryFlavor="NETFLIX_AND_CHILL"
          watchRegion="ES"
          subscriptions={[]}
          onFlavorUpdated={vi.fn()}
          onAccountRestored={onAccountRestored}
          onClose={vi.fn()}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    const csvInput = screen.getByLabelText(/import imdb ratings csv/i) as HTMLInputElement;
    const csvFile = new File(['Const,Your Rating\ntt0133093,9\n'], 'ratings.csv', { type: 'text/csv' });
    fireEvent.change(csvInput, { target: { files: [csvFile] } });

    await waitFor(() => {
      expect(previewImdbRatingsImport).toHaveBeenCalledWith(csvFile, false);
    });
    expect(await screen.findByText(/imdb ratings preview/i)).toBeInTheDocument();

    const overwriteCheckbox = screen.getByRole('checkbox', {
      name: /overwrite conflicting existing ratings/i,
    });
    fireEvent.click(overwriteCheckbox);

    await waitFor(() => {
      expect(previewImdbRatingsImport).toHaveBeenLastCalledWith(csvFile, true);
    });

    fireEvent.click(screen.getByRole('button', { name: /import ratings/i }));

    await waitFor(() => {
      expect(importImdbRatings).toHaveBeenCalledWith(csvFile, true);
    });
    await waitFor(() => {
      expect(onAccountRestored).toHaveBeenCalledTimes(1);
    });
    expect(await screen.findByText(/imdb ratings imported/i)).toBeInTheDocument();
  });
});
