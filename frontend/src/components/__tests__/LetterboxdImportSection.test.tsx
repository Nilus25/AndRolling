import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import type {
  LetterboxdImportJobStatusResponse,
  LetterboxdImportPreviewResponse,
} from '../../types/api';
import { I18nProvider } from '../../i18n';
import { LetterboxdImportSection } from '../LetterboxdImportSection';

describe('LetterboxdImportSection', () => {
  it('previews zip archive, toggles lists, polls active job progress, and displays completion report', async () => {
    const previewResponse: LetterboxdImportPreviewResponse = {
      watchedCount: 1200,
      ratingsCount: 1150,
      diaryCount: 900,
      reviewsCount: 640,
      watchlistCount: 180,
      orphanedCount: 4,
      detectedLists: [
        { slug: 'horror', name: 'Horror', itemCount: 55, tags: ['allstats'] },
        { slug: 'marvel', name: 'Marvel', itemCount: 32, tags: [] },
      ],
      uniqueTitles: 1400,
      matchedInCatalog: 1250,
      needsExternalLookup: 150,
      externalLookupCap: 3000,
      warnings: [],
    };

    const runningJob: LetterboxdImportJobStatusResponse = {
      jobId: 'job-1',
      phase: 'RESOLVING_TITLES',
      processedTitles: 1320,
      totalTitlesToResolve: 1400,
      currentStepLabel: 'Resolving titles (1320 / 1400)',
      startedAt: '2026-12-10T14:00:00Z',
      updatedAt: '2026-12-10T14:00:02Z',
      report: null,
      error: null,
    };

    const completedJob: LetterboxdImportJobStatusResponse = {
      jobId: 'job-1',
      phase: 'COMPLETED',
      processedTitles: 1400,
      totalTitlesToResolve: 1400,
      currentStepLabel: 'Completed',
      startedAt: '2026-12-10T14:00:00Z',
      updatedAt: '2026-12-10T14:00:05Z',
      report: {
        matchedInCatalog: 1250,
        newlyCataloged: 148,
        resolvedViaBoxdIt: 12,
        seenAdded: 900,
        ratingsAdded: 800,
        ratingsUpdated: 10,
        reviewsAdded: 600,
        reviewsSkippedAsDuplicate: 40,
        reviewsTruncated: 0,
        watchlistsCreated: 2,
        watchlistsUpdated: 0,
        watchlistItemsLinked: 210,
        unresolvedTitles: [{ title: 'Obscure Short', year: 2021, reason: 'NOT_FOUND' }],
        warnings: [],
      },
      error: null,
    };

    const onImportCompleted = vi.fn().mockResolvedValue(undefined);
    const previewLetterboxdImport = vi.fn().mockResolvedValue(previewResponse);
    const startLetterboxdImport = vi.fn().mockResolvedValue(runningJob);
    const getActiveLetterboxdImportJob = vi.fn().mockResolvedValue(null);
    const getLetterboxdImportJob = vi.fn().mockResolvedValue(completedJob);

    const apiClient = {
      previewLetterboxdImport,
      startLetterboxdImport,
      getActiveLetterboxdImportJob,
      getLetterboxdImportJob,
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <LetterboxdImportSection apiClient={apiClient} onImportCompleted={onImportCompleted} />
      </I18nProvider>,
    );

    const fileInput = screen.getByLabelText('Choose Letterboxd .zip archive or .csv list');
    const file = new File([new Uint8Array([80, 75, 3, 4])], 'letterboxd-export.zip', {
      type: 'application/zip',
    });
    fireEvent.change(fileInput, { target: { files: [file] } });

    await waitFor(() => {
      expect(screen.getByText('Letterboxd import preview')).toBeInTheDocument();
    });
    expect(screen.getByText(/1400 unique titles: 1250 matched instantly/i)).toBeInTheDocument();

    fireEvent.click(screen.getByLabelText(/Marvel/i));
    fireEvent.click(screen.getByRole('button', { name: 'Start Letterboxd import' }));

    await waitFor(() => {
      expect(startLetterboxdImport).toHaveBeenCalledWith(
        file,
        expect.objectContaining({
          importWatched: true,
          importRatings: true,
          importDiaryAndReviews: true,
          importWatchlist: true,
          selectedListSlugs: ['horror'],
        }),
      );
    });

    await waitFor(
      () => {
        expect(screen.getByText('Letterboxd library imported.')).toBeInTheDocument();
      },
      { timeout: 3000 },
    );

    expect(onImportCompleted).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole('button', { name: /1 titles could not be matched/i }));
    expect(screen.getByText('Obscure Short (2021)')).toBeInTheDocument();
  });

  it('reconnects automatically to an already running active job on mount', async () => {
    const runningJob: LetterboxdImportJobStatusResponse = {
      jobId: 'job-active',
      phase: 'RESOLVING_TITLES',
      processedTitles: 400,
      totalTitlesToResolve: 1000,
      currentStepLabel: 'Resolving titles (400 / 1000)',
      startedAt: '2026-12-10T14:00:00Z',
      updatedAt: '2026-12-10T14:00:02Z',
      report: null,
      error: null,
    };

    const apiClient = {
      getActiveLetterboxdImportJob: vi.fn().mockResolvedValue(runningJob),
      getLetterboxdImportJob: vi.fn().mockResolvedValue(runningJob),
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <LetterboxdImportSection apiClient={apiClient} />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText('Importing your Letterboxd library')).toBeInTheDocument();
    });
    expect(screen.getByText('400 / 1000 titles')).toBeInTheDocument();
  });
});
