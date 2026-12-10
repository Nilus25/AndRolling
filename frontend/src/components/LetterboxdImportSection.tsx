import { useEffect, useRef, useState, type ChangeEvent } from 'react';
import { AlertTriangle, Check, ChevronDown, ChevronUp, Loader2, Upload } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import type {
  LetterboxdImportJobStatusResponse,
  LetterboxdImportOptionsPayload,
  LetterboxdImportPreviewResponse,
} from '../types/api';
import { getErrorMessage } from '../utils/errors';
import { ErrorBanner } from './ui/ErrorBanner';

interface LetterboxdImportSectionProps {
  apiClient?: ApiClient;
  onImportCompleted?: () => Promise<void> | void;
  onCsvFileSelected?: (file: File) => void;
  sectionRef?: { current: HTMLDivElement | null };
  highlight?: boolean;
}

const POLL_INTERVAL_MS = 800;

export function LetterboxdImportSection({
  apiClient = api,
  onImportCompleted,
  onCsvFileSelected,
  sectionRef,
  highlight = false,
}: LetterboxdImportSectionProps) {
  const { t } = useI18n();
  const inputRef = useRef<HTMLInputElement | null>(null);
  const completedCallbackRef = useRef(onImportCompleted);

  useEffect(() => {
    completedCallbackRef.current = onImportCompleted;
  }, [onImportCompleted]);

  const [zipFile, setZipFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<LetterboxdImportPreviewResponse | null>(null);
  const [previewing, setPreviewing] = useState(false);
  const [starting, setStarting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [importWatched, setImportWatched] = useState(true);
  const [importRatings, setImportRatings] = useState(true);
  const [importDiaryAndReviews, setImportDiaryAndReviews] = useState(true);
  const [importWatchlist, setImportWatchlist] = useState(true);
  const [watchlistName, setWatchlistName] = useState('Letterboxd Watchlist');
  const [selectedSlugs, setSelectedSlugs] = useState<string[]>([]);
  const [importListTags, setImportListTags] = useState(false);
  const [includeOrphaned, setIncludeOrphaned] = useState(false);
  const [overwriteConflicts, setOverwriteConflicts] = useState(false);

  const [job, setJob] = useState<LetterboxdImportJobStatusResponse | null>(null);
  const [showUnresolved, setShowUnresolved] = useState(false);

  useEffect(() => {
    const fetchActive = apiClient.getActiveLetterboxdImportJob;
    if (typeof fetchActive !== 'function') return;
    const controller = new AbortController();
    void fetchActive(controller.signal)
      .then((activeJob) => {
        if (activeJob && !controller.signal.aborted) {
          setJob(activeJob);
        }
      })
      .catch(() => {});
    return () => controller.abort();
  }, [apiClient]);

  const activeJobId = job && job.phase !== 'COMPLETED' && job.phase !== 'FAILED' ? job.jobId : null;

  useEffect(() => {
    const fetchJob = apiClient.getLetterboxdImportJob;
    if (!activeJobId || typeof fetchJob !== 'function') return;
    let cancelled = false;
    const controller = new AbortController();
    const timer = window.setInterval(() => {
      void fetchJob(activeJobId, controller.signal)
        .then((next) => {
          if (cancelled) return;
          setJob(next);
          if (next.phase === 'COMPLETED') {
            window.clearInterval(timer);
            void completedCallbackRef.current?.();
          } else if (next.phase === 'FAILED') {
            window.clearInterval(timer);
            setError(next.error ?? 'Letterboxd import failed.');
          }
        })
        .catch(() => {});
    }, POLL_INTERVAL_MS);

    return () => {
      cancelled = true;
      controller.abort();
      window.clearInterval(timer);
    };
  }, [activeJobId, apiClient]);

  const isRunning = Boolean(activeJobId);

  const runPreview = async (file: File) => {
    if (typeof apiClient.previewLetterboxdImport !== 'function') return;
    setError(null);
    setJob(null);
    setPreviewing(true);
    try {
      const next = await apiClient.previewLetterboxdImport(file);
      setPreview(next);
      setSelectedSlugs(next.detectedLists.map((list) => list.slug));
    } catch (err: unknown) {
      setError(getErrorMessage(err));
      setPreview(null);
      setZipFile(null);
    } finally {
      setPreviewing(false);
    }
  };

  const handleFileChange = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0] ?? null;
    e.target.value = '';
    if (!file) return;
    if (onCsvFileSelected && file.name.toLowerCase().endsWith('.csv')) {
      setZipFile(null);
      setPreview(null);
      setError(null);
      onCsvFileSelected(file);
      return;
    }
    setZipFile(file);
    void runPreview(file);
  };

  const handleStartImport = async () => {
    if (!zipFile || !preview || typeof apiClient.startLetterboxdImport !== 'function' || starting || isRunning) {
      return;
    }
    setError(null);
    setShowUnresolved(false);
    setStarting(true);
    const options: LetterboxdImportOptionsPayload = {
      importWatched,
      importRatings,
      importDiaryAndReviews,
      importWatchlist,
      watchlistName: watchlistName.trim() || 'Letterboxd Watchlist',
      selectedListSlugs: selectedSlugs,
      importListTags,
      includeOrphaned,
      overwriteConflicts,
    };
    try {
      const started = await apiClient.startLetterboxdImport(zipFile, options);
      setJob(started);
      setPreview(null);
      setZipFile(null);
      if (started.phase === 'COMPLETED') {
        await completedCallbackRef.current?.();
      } else if (started.phase === 'FAILED') {
        setError(started.error ?? 'Letterboxd import failed.');
      }
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setStarting(false);
    }
  };

  const handleCancelPreview = () => {
    setZipFile(null);
    setPreview(null);
    setError(null);
  };

  const toggleListSlug = (slug: string) => {
    setSelectedSlugs((prev) =>
      prev.includes(slug) ? prev.filter((item) => item !== slug) : [...prev, slug],
    );
  };

  const progressPercent =
    job && job.totalTitlesToResolve > 0
      ? Math.min(100, Math.round((job.processedTitles / job.totalTitlesToResolve) * 100))
      : 0;

  return (
    <div
      ref={sectionRef}
      className={`space-y-2.5 rounded-lg p-2.5 transition ${
        highlight ? 'border border-[#00E5FF]/60 bg-[#061326]/70' : ''
      }`}
    >
      <p className="text-[11px] leading-relaxed text-purple-200/80">
        {t('account.letterboxdHint')}
      </p>

      <input
        ref={inputRef}
        type="file"
        accept={onCsvFileSelected ? '.zip,.csv,application/zip,application/x-zip-compressed,text/csv' : '.zip,application/zip,application/x-zip-compressed'}
        onChange={handleFileChange}
        className="sr-only"
        aria-label={t('account.letterboxdButton')}
      />

      <button
        type="button"
        onClick={() => inputRef.current?.click()}
        disabled={previewing || starting || isRunning}
        className="inline-flex w-full items-center justify-center gap-2 rounded border-2 border-[#00E5FF]/65 bg-[#061326] px-3 py-2 text-xs font-extrabold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15 disabled:opacity-50"
      >
        <Upload className="h-3.5 w-3.5" aria-hidden="true" />
        <span>{t('account.letterboxdButton')}</span>
      </button>

      {error && <ErrorBanner message={error} onDismiss={() => setError(null)} compact />}

      {job && job.phase !== 'COMPLETED' && job.phase !== 'FAILED' && (
        <div
          role="status"
          className="space-y-2 rounded-lg border border-[#00E5FF]/65 bg-[#061326] p-3 text-xs text-cyan-100"
        >
          <div className="flex items-center justify-between gap-2 font-bold text-[#00E5FF]">
            <span className="inline-flex items-center gap-1.5">
              <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
              <span>{t('account.letterboxdRunningTitle')}</span>
            </span>
            <span className="font-mono text-[11px]">
              {t('account.letterboxdProgressCount', {
                processed: job.processedTitles,
                total: job.totalTitlesToResolve,
              })}
            </span>
          </div>
          <div className="h-2 w-full overflow-hidden rounded-full bg-[#090118] border border-cyan-500/30">
            <div
              className="h-full bg-gradient-to-r from-[#00E5FF] to-[#39FF14] transition-all duration-300"
              style={{ width: `${progressPercent}%` }}
            />
          </div>
          <p className="text-[11px] text-cyan-100/80">{job.currentStepLabel}</p>
        </div>
      )}

      {job && job.phase === 'COMPLETED' && job.report && (
        <div
          role="status"
          className="space-y-1.5 rounded border border-[#39FF14]/70 bg-[#07240D] px-3 py-2.5 text-xs text-[#39FF14]"
        >
          <div className="flex items-center gap-1.5 font-bold">
            <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span>{t('account.letterboxdSuccess')}</span>
          </div>
          <ul className="space-y-0.5 text-[11px] text-green-200/90">
            <li>
              {t('account.letterboxdSummaryCatalog', {
                matched: job.report.matchedInCatalog,
                added: job.report.newlyCataloged,
                boxdit: job.report.resolvedViaBoxdIt,
              })}
            </li>
            <li>
              {t('account.letterboxdSummaryActivity', {
                seen: job.report.seenAdded,
                ratingsAdded: job.report.ratingsAdded,
                ratingsUpdated: job.report.ratingsUpdated,
                reviewsAdded: job.report.reviewsAdded,
                reviewsDupes: job.report.reviewsSkippedAsDuplicate,
              })}
            </li>
            <li>
              {t('account.letterboxdSummaryWatchlists', {
                created: job.report.watchlistsCreated,
                updated: job.report.watchlistsUpdated,
                linked: job.report.watchlistItemsLinked,
              })}
            </li>
          </ul>
          {job.report.reviewsTruncated > 0 && (
            <p className="text-[11px] text-amber-200">
              {t('account.letterboxdTruncatedNotice', { count: job.report.reviewsTruncated })}
            </p>
          )}
          {job.report.unresolvedTitles.length > 0 && (
            <div className="pt-1">
              <button
                type="button"
                onClick={() => setShowUnresolved((prev) => !prev)}
                className="inline-flex items-center gap-1 text-[11px] font-bold text-amber-300 hover:underline"
              >
                {showUnresolved ? (
                  <ChevronUp className="h-3.5 w-3.5" aria-hidden="true" />
                ) : (
                  <ChevronDown className="h-3.5 w-3.5" aria-hidden="true" />
                )}
                <span>
                  {t('account.letterboxdUnresolvedToggle', {
                    count: job.report.unresolvedTitles.length,
                  })}
                </span>
              </button>
              {showUnresolved && (
                <ul className="scrollbar-none mt-1.5 max-h-32 overflow-y-auto space-y-0.5 rounded border border-amber-400/30 bg-[#090118]/80 p-2 text-[11px] text-amber-200/90">
                  {job.report.unresolvedTitles.slice(0, 100).map((item, idx) => (
                    <li key={`${item.title}-${item.year ?? 'x'}-${idx}`}>
                      {item.title}
                      {item.year ? ` (${item.year})` : ''}
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}
        </div>
      )}

      {preview && (
        <div className="space-y-2.5 rounded-lg border border-[#00E5FF]/55 bg-[#090118] p-3 text-xs">
          <div className="flex items-center justify-between gap-2">
            <span className="font-extrabold text-[#00E5FF]">
              {t('account.letterboxdPreviewTitle')}
            </span>
            {zipFile && (
              <span className="truncate text-[11px] text-purple-200/70" title={zipFile.name}>
                {zipFile.name}
              </span>
            )}
          </div>

          <p className="text-[11px] text-cyan-100/90">
            {t('account.letterboxdCatalogSummary', {
              total: preview.uniqueTitles,
              matched: preview.matchedInCatalog,
              lookup: preview.needsExternalLookup,
              cap: preview.externalLookupCap,
            })}
          </p>

          <div className="space-y-1.5 rounded border border-purple-500/35 bg-[#14062B]/60 p-2 text-[11px] text-purple-100">
            {preview.watchedCount > 0 && (
              <label className="flex items-center gap-2 cursor-pointer">
                <input
                  type="checkbox"
                  checked={importWatched}
                  onChange={(e) => setImportWatched(e.target.checked)}
                  className="h-3.5 w-3.5 accent-[#00E5FF]"
                />
                <span>
                  {t('account.letterboxdWatchedLabel', { count: preview.watchedCount })}
                </span>
              </label>
            )}
            {preview.ratingsCount > 0 && (
              <label className="flex items-center gap-2 cursor-pointer">
                <input
                  type="checkbox"
                  checked={importRatings}
                  onChange={(e) => setImportRatings(e.target.checked)}
                  className="h-3.5 w-3.5 accent-[#00E5FF]"
                />
                <span>
                  {t('account.letterboxdRatingsLabel', { count: preview.ratingsCount })}
                </span>
              </label>
            )}
            {(preview.diaryCount > 0 || preview.reviewsCount > 0) && (
              <label className="flex items-center gap-2 cursor-pointer">
                <input
                  type="checkbox"
                  checked={importDiaryAndReviews}
                  onChange={(e) => setImportDiaryAndReviews(e.target.checked)}
                  className="h-3.5 w-3.5 accent-[#00E5FF]"
                />
                <span>
                  {t('account.letterboxdDiaryLabel', {
                    diary: preview.diaryCount,
                    reviews: preview.reviewsCount,
                  })}
                </span>
              </label>
            )}
            {preview.watchlistCount > 0 && (
              <div className="space-y-1">
                <label className="flex items-center gap-2 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={importWatchlist}
                    onChange={(e) => setImportWatchlist(e.target.checked)}
                    className="h-3.5 w-3.5 accent-[#00E5FF]"
                  />
                  <span>
                    {t('account.letterboxdWatchlistLabel', { count: preview.watchlistCount })}
                  </span>
                </label>
                {importWatchlist && (
                  <input
                    type="text"
                    value={watchlistName}
                    maxLength={100}
                    aria-label={t('account.letterboxdWatchlistNameLabel')}
                    onChange={(e) => setWatchlistName(e.target.value)}
                    className="ml-5 w-[calc(100%-1.25rem)] rounded border border-purple-500/45 bg-[#090118] px-2 py-1 text-[11px] text-white focus:border-[#00E5FF] focus:outline-none"
                  />
                )}
              </div>
            )}
          </div>

          {preview.detectedLists.length > 0 && (
            <div className="space-y-1.5 rounded border border-purple-500/35 bg-[#14062B]/60 p-2 text-[11px]">
              <div className="flex items-center justify-between gap-2">
                <span className="font-bold text-purple-100">
                  {t('account.letterboxdListsHeading', {
                    selected: selectedSlugs.length,
                    total: preview.detectedLists.length,
                  })}
                </span>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => setSelectedSlugs(preview.detectedLists.map((l) => l.slug))}
                    className="text-[10px] font-bold text-[#00E5FF] hover:underline"
                  >
                    {t('account.letterboxdSelectAll')}
                  </button>
                  <button
                    type="button"
                    onClick={() => setSelectedSlugs([])}
                    className="text-[10px] font-bold text-purple-300 hover:underline"
                  >
                    {t('account.letterboxdSelectNone')}
                  </button>
                </div>
              </div>
              <div className="scrollbar-none max-h-36 overflow-y-auto space-y-1 pr-1">
                {preview.detectedLists.map((list) => (
                  <label key={list.slug} className="flex items-center justify-between gap-2 cursor-pointer text-purple-100/90">
                    <span className="flex items-center gap-2 min-w-0">
                      <input
                        type="checkbox"
                        checked={selectedSlugs.includes(list.slug)}
                        onChange={() => toggleListSlug(list.slug)}
                        className="h-3.5 w-3.5 shrink-0 accent-[#00E5FF]"
                      />
                      <span className="truncate">{list.name}</span>
                    </span>
                    <span className="shrink-0 font-mono text-[10px] text-purple-300/75">
                      ({list.itemCount})
                    </span>
                  </label>
                ))}
              </div>
              <label className="flex items-center gap-2 pt-1 border-t border-purple-500/25 text-purple-200/85 cursor-pointer">
                <input
                  type="checkbox"
                  checked={importListTags}
                  onChange={(e) => setImportListTags(e.target.checked)}
                  className="h-3.5 w-3.5 accent-[#9B6BFF]"
                />
                <span>{t('account.letterboxdImportTagsLabel')}</span>
              </label>
            </div>
          )}

          {preview.orphanedCount > 0 && (
            <label className="flex items-center gap-2 rounded border border-purple-500/35 bg-[#14062B]/60 p-2 text-[11px] text-purple-100 cursor-pointer">
              <input
                type="checkbox"
                checked={includeOrphaned}
                onChange={(e) => setIncludeOrphaned(e.target.checked)}
                className="h-3.5 w-3.5 accent-[#FFE600]"
              />
              <span>
                {t('account.letterboxdIncludeOrphanedLabel', { count: preview.orphanedCount })}
              </span>
            </label>
          )}

          <label className="flex items-center gap-2 rounded border border-purple-500/35 bg-[#14062B]/60 p-2 text-[11px] text-purple-100 cursor-pointer">
            <input
              type="checkbox"
              checked={overwriteConflicts}
              onChange={(e) => setOverwriteConflicts(e.target.checked)}
              className="h-3.5 w-3.5 accent-[#FFE600]"
            />
            <span>{t('account.letterboxdOverwriteLabel')}</span>
          </label>

          {preview.warnings.length > 0 && (
            <div className="flex items-start gap-1.5 rounded border border-amber-400/50 bg-amber-950/30 px-2.5 py-2 text-[11px] text-amber-200">
              <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-300" aria-hidden="true" />
              <span>{preview.warnings[0]}</span>
            </div>
          )}

          <div className="flex items-center gap-2 pt-1">
            <button
              type="button"
              onClick={() => void handleStartImport()}
              disabled={starting || isRunning}
              className="flex-1 rounded border-2 border-[#39FF14] bg-[#39FF14]/15 px-3 py-1.5 text-xs font-extrabold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118] disabled:opacity-50"
            >
              {t('account.letterboxdConfirmButton')}
            </button>
            <button
              type="button"
              onClick={handleCancelPreview}
              disabled={starting}
              className="rounded border border-purple-400/50 bg-[#14062B] px-3 py-1.5 text-xs font-bold text-purple-200 transition hover:border-purple-300 hover:text-white disabled:opacity-50"
            >
              {t('account.importCancelButton')}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
