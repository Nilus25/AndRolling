import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n';
import type { AccountImportReportResponse } from '../../types/api';
import { ImportModal } from '../ImportModal';

function makeBackupReport(overrides: Partial<AccountImportReportResponse> = {}): AccountImportReportResponse {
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

describe('ImportModal (unified Letterboxd, IMDb, and AndRolling importer)', () => {
  it('handles standalone Letterboxd CSV in the Letterboxd tab with suggestedName autofill', async () => {
    const previewWatchlistImport = vi.fn().mockResolvedValue({
      totalRows: 5,
      matchedInCatalog: 4,
      needsExternalLookup: 1,
      hasPersonalData: false,
      watchStatusToAdd: 0,
      ratingsToAdd: 0,
      ratingsToUpdate: 0,
      reviewsToAdd: 0,
      skippedItems: [],
      suggestedName: 'Horror Gems',
    });
    const onImportWatchlist = vi.fn().mockResolvedValue(true);
    const onAccountRestored = vi.fn().mockResolvedValue(undefined);
    const apiClient = {
      getActiveLetterboxdImportJob: vi.fn().mockResolvedValue(null),
      previewWatchlistImport,
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <ImportModal
          initialTab="letterboxd"
          apiClient={apiClient}
          onImportWatchlist={onImportWatchlist}
          onAccountRestored={onAccountRestored}
          onClose={vi.fn()}
        />
      </I18nProvider>,
    );

    const fileInput = screen.getByLabelText('Choose Letterboxd .zip archive or .csv list');
    const csvFile = new File(['Letterboxd list export v7\n'], 'horror.csv', { type: 'text/csv' });
    fireEvent.change(fileInput, { target: { files: [csvFile] } });

    await waitFor(() => {
      expect(previewWatchlistImport).toHaveBeenCalledWith(csvFile, {
        applyPersonalData: true,
        overwriteConflicts: false,
      });
    });

    const nameInput = screen.getByLabelText('New watchlist name') as HTMLInputElement;
    await waitFor(() => {
      expect(nameInput.value).toBe('Horror Gems');
    });

    fireEvent.click(screen.getByRole('button', { name: 'Import CSV' }));
    await waitFor(() => {
      expect(onImportWatchlist).toHaveBeenCalledWith('Horror Gems', csvFile, {
        applyPersonalData: true,
        overwriteConflicts: false,
      });
    });
    expect(screen.getByText(/Imported watchlist "Horror Gems"\./i)).toBeInTheDocument();
  });

  it('auto-detects IMDb ratings CSV vs creating a watchlist on the IMDb tab', async () => {
    const previewImdbRatingsImport = vi.fn().mockResolvedValue({
      dryRun: true,
      overwriteConflicts: false,
      totalRows: 3,
      matchedInCatalog: 3,
      newlyCatalogedCount: 0,
      needsExternalLookup: 0,
      watchStatusToAdd: 3,
      ratingsToAdd: 3,
      ratingsToUpdate: 0,
      reviewsToAdd: 2,
      reviewsSkippedAsDuplicate: 0,
      skippedItems: [],
    });
    const previewWatchlistImport = vi.fn().mockResolvedValue({
      totalRows: 3,
      matchedInCatalog: 3,
      needsExternalLookup: 0,
      hasPersonalData: true,
      watchStatusToAdd: 3,
      ratingsToAdd: 3,
      ratingsToUpdate: 1,
      reviewsToAdd: 2,
      skippedItems: [],
    });
    const importImdbRatings = vi.fn().mockResolvedValue({
      dryRun: false,
      overwriteConflicts: true,
      totalRows: 3,
      matchedInCatalog: 3,
      newlyCatalogedCount: 0,
      needsExternalLookup: 0,
      watchStatusToAdd: 3,
      ratingsToAdd: 3,
      ratingsToUpdate: 1,
      reviewsToAdd: 2,
      reviewsSkippedAsDuplicate: 0,
      skippedItems: [],
    });
    const onImportWatchlist = vi.fn().mockResolvedValue(true);
    const onAccountRestored = vi.fn().mockResolvedValue(undefined);
    const apiClient = {
      getActiveLetterboxdImportJob: vi.fn().mockResolvedValue(null),
      previewImdbRatingsImport,
      previewWatchlistImport,
      importImdbRatings,
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <ImportModal
          initialTab="imdb"
          apiClient={apiClient}
          onImportWatchlist={onImportWatchlist}
          onAccountRestored={onAccountRestored}
          onClose={vi.fn()}
        />
      </I18nProvider>,
    );

    const imdbInput = screen.getByLabelText('Choose IMDb CSV...');
    const ratingsFile = new File(['Const,Your Rating\ntt0133093,9\n'], 'ratings.csv', {
      type: 'text/csv',
    });
    fireEvent.change(imdbInput, { target: { files: [ratingsFile] } });

    await waitFor(() => {
      expect(previewImdbRatingsImport).toHaveBeenCalledWith(ratingsFile, false);
    });

    const saveAsWatchlistCheckbox = screen.getByRole('checkbox', {
      name: /also save as a new watchlist/i,
    }) as HTMLInputElement;
    expect(saveAsWatchlistCheckbox.checked).toBe(false);

    fireEvent.click(screen.getByRole('checkbox', { name: /overwrite conflicting existing ratings/i }));
    await waitFor(() => {
      expect(previewImdbRatingsImport).toHaveBeenLastCalledWith(ratingsFile, true);
    });

    fireEvent.click(screen.getByRole('button', { name: 'Import CSV' }));
    await waitFor(() => {
      expect(importImdbRatings).toHaveBeenCalledWith(ratingsFile, true);
    });
    expect(screen.getByText(/IMDb ratings imported\./i)).toBeInTheDocument();

    const listFile = new File(['Const\ntt0133093\n'], 'my-watchlist.csv', { type: 'text/csv' });
    fireEvent.change(imdbInput, { target: { files: [listFile] } });
    await waitFor(() => {
      expect(previewWatchlistImport).toHaveBeenCalledWith(listFile, {
        applyPersonalData: true,
        overwriteConflicts: false,
      });
    });
    const nameInput = screen.getByLabelText('New watchlist name') as HTMLInputElement;
    expect(nameInput.value).toBe('My watchlist');
    fireEvent.click(screen.getByRole('button', { name: 'Import CSV' }));
    await waitFor(() => {
      expect(onImportWatchlist).toHaveBeenCalledWith('My watchlist', listFile, {
        applyPersonalData: true,
        overwriteConflicts: false,
      });
    });
  });

  it('previews, toggles overwrite, and restores JSON backup on the And... Rolling! tab', async () => {
    const previewAccountImport = vi
      .fn()
      .mockResolvedValueOnce(makeBackupReport())
      .mockResolvedValueOnce(
        makeBackupReport({
          overwriteConflicts: true,
          watchlistsToMerge: 0,
          watchlistsToOverwrite: 1,
        }),
      );
    const importAccountBackup = vi
      .fn()
      .mockResolvedValueOnce(makeBackupReport({ dryRun: false, overwriteConflicts: true }));
    const onAccountRestored = vi.fn().mockResolvedValue(undefined);
    const apiClient = {
      getActiveLetterboxdImportJob: vi.fn().mockResolvedValue(null),
      previewAccountImport,
      importAccountBackup,
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <ImportModal
          initialTab="androlling"
          apiClient={apiClient}
          onAccountRestored={onAccountRestored}
          onClose={vi.fn()}
        />
      </I18nProvider>,
    );

    const backupInput = screen.getByLabelText('Choose backup (.json) or watchlist (.csv)...');
    const backupFile = new File(['{"schemaVersion":2}'], 'backup.json', { type: 'application/json' });
    fireEvent.change(backupInput, { target: { files: [backupFile] } });

    await waitFor(() => {
      expect(previewAccountImport).toHaveBeenCalledWith(backupFile, false);
    });

    fireEvent.click(
      screen.getByRole('checkbox', { name: /overwrite conflicting watchlists, ratings, and preferences/i }),
    );
    await waitFor(() => {
      expect(previewAccountImport).toHaveBeenLastCalledWith(backupFile, true);
    });

    fireEvent.click(screen.getByRole('button', { name: /confirm restore/i }));
    await waitFor(() => {
      expect(importAccountBackup).toHaveBeenCalledWith(backupFile, true);
    });
    expect(onAccountRestored).toHaveBeenCalledTimes(1);
    expect(screen.getByText(/account backup restored/i)).toBeInTheDocument();
  });
});
