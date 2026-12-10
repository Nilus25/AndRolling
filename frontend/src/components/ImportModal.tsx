import { useCallback, useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react';
import { AlertTriangle, ArrowLeft, Check, Film, FolderOpen, Sparkles, Upload, X } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import type {
  AccountImportReportResponse,
  ImdbRatingsImportReportResponse,
  WatchlistImportPreviewResponse,
} from '../types/api';
import { getErrorMessage } from '../utils/errors';
import { LetterboxdImportSection } from './LetterboxdImportSection';
import { ErrorBanner } from './ui/ErrorBanner';
import { Modal } from './ui/Modal';

export type ImportSourceTab = 'letterboxd' | 'imdb' | 'androlling';

interface ImportModalProps {
  initialTab?: ImportSourceTab;
  apiClient?: ApiClient;
  onImportWatchlist?: (
    name: string,
    file: File,
    options?: { applyPersonalData?: boolean; overwriteConflicts?: boolean },
  ) => Promise<boolean>;
  onAccountRestored?: () => Promise<void> | void;
  onClose: () => void;
}

function suggestNameFromFile(fileName: string): string {
  const stem = fileName.replace(/\.(csv|zip|json)$/i, '').trim();
  if (!stem || /^ratings$/i.test(stem)) {
    return 'IMDb Ratings';
  }
  const normalized = stem.replace(/[-_]+/g, ' ').trim();
  return normalized.charAt(0).toUpperCase() + normalized.slice(1);
}

interface CsvImportFlowProps {
  source: ImportSourceTab;
  file: File;
  apiClient: ApiClient;
  onImportWatchlist?: ImportModalProps['onImportWatchlist'];
  onAccountRestored?: ImportModalProps['onAccountRestored'];
  onReset: () => void;
}

function CsvImportFlow({
  source,
  file,
  apiClient,
  onImportWatchlist,
  onAccountRestored,
  onReset,
}: CsvImportFlowProps) {
  const { t } = useI18n();
  const isImdb = source === 'imdb';
  const looksLikeImdbRatings = isImdb && /rating/i.test(file.name);

  const [saveAsWatchlist, setSaveAsWatchlist] = useState(!looksLikeImdbRatings);
  const [watchlistName, setWatchlistName] = useState(() => suggestNameFromFile(file.name));
  const [applyPersonalData, setApplyPersonalData] = useState(true);
  const [overwriteConflicts, setOverwriteConflicts] = useState(false);

  const [preview, setPreview] = useState<WatchlistImportPreviewResponse | null>(null);
  const [imdbPreview, setImdbPreview] = useState<ImdbRatingsImportReportResponse | null>(null);
  const [loadingPreview, setLoadingPreview] = useState(true);
  const [importing, setImporting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [completedImdbReport, setCompletedImdbReport] = useState<ImdbRatingsImportReportResponse | null>(null);
  const [completedWatchlistName, setCompletedWatchlistName] = useState<string | null>(null);

  const loadPreview = useCallback(
    async (
      targetFile: File,
      nextSaveAsWatchlist: boolean,
      nextApplyPersonal: boolean,
      nextOverwrite: boolean,
    ) => {
      setError(null);
      setCompletedImdbReport(null);
      setCompletedWatchlistName(null);
      setLoadingPreview(true);
      try {
        if (isImdb && !nextSaveAsWatchlist && typeof apiClient.previewImdbRatingsImport === 'function') {
          const rep = await apiClient.previewImdbRatingsImport(targetFile, nextOverwrite);
          setImdbPreview(rep);
          setPreview(null);
        } else if (typeof apiClient.previewWatchlistImport === 'function') {
          const prev = await apiClient.previewWatchlistImport(targetFile, {
            applyPersonalData: nextApplyPersonal,
            overwriteConflicts: nextOverwrite,
          });
          setPreview(prev);
          setImdbPreview(null);
          if (prev.suggestedName) {
            setWatchlistName((curr) =>
              curr === suggestNameFromFile(targetFile.name) || !curr.trim() ? prev.suggestedName! : curr,
            );
          }
        }
      } catch (err: unknown) {
        setError(getErrorMessage(err));
        setPreview(null);
        setImdbPreview(null);
      } finally {
        setLoadingPreview(false);
      }
    },
    [apiClient, isImdb],
  );

  useEffect(() => {
    let cancelled = false;
    const defaultWatchlist = !(isImdb && /rating/i.test(file.name));
    const fetchInitial = async () => {
      try {
        if (isImdb && !defaultWatchlist && typeof apiClient.previewImdbRatingsImport === 'function') {
          const rep = await apiClient.previewImdbRatingsImport(file, false);
          if (!cancelled) {
            setImdbPreview(rep);
            setPreview(null);
          }
        } else if (typeof apiClient.previewWatchlistImport === 'function') {
          const prev = await apiClient.previewWatchlistImport(file, {
            applyPersonalData: true,
            overwriteConflicts: false,
          });
          if (!cancelled) {
            setPreview(prev);
            setImdbPreview(null);
            if (prev.suggestedName) {
              setWatchlistName((curr) =>
                curr === suggestNameFromFile(file.name) || !curr.trim() ? prev.suggestedName! : curr,
              );
            }
          }
        }
      } catch (err: unknown) {
        if (!cancelled) {
          setError(getErrorMessage(err));
          setPreview(null);
          setImdbPreview(null);
        }
      } finally {
        if (!cancelled) {
          setLoadingPreview(false);
        }
      }
    };
    void fetchInitial();
    return () => {
      cancelled = true;
    };
  }, [apiClient, file, isImdb]);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (importing) return;
    setError(null);
    setImporting(true);
    try {
      if (isImdb && !saveAsWatchlist) {
        const result = await apiClient.importImdbRatings(file, overwriteConflicts);
        setCompletedImdbReport(result);
        setImdbPreview(null);
        await onAccountRestored?.();
      } else if (onImportWatchlist) {
        const targetName = watchlistName.trim() || suggestNameFromFile(file.name);
        const ok = await onImportWatchlist(targetName, file, {
          applyPersonalData,
          overwriteConflicts,
        });
        if (ok) {
          setCompletedWatchlistName(targetName);
          setPreview(null);
          await onAccountRestored?.();
        }
      }
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setImporting(false);
    }
  };

  const activeRowsSummary = imdbPreview
    ? {
        total: imdbPreview.totalRows,
        matched: imdbPreview.matchedInCatalog,
        lookup: imdbPreview.needsExternalLookup,
        skipped: imdbPreview.skippedItems.length,
        hasPersonal: true,
        seen: imdbPreview.watchStatusToAdd,
        ratings: imdbPreview.ratingsToAdd,
        ratingsUpdate: imdbPreview.ratingsToUpdate,
        reviews: imdbPreview.reviewsToAdd,
      }
    : preview
      ? {
          total: preview.totalRows,
          matched: preview.matchedInCatalog,
          lookup: preview.needsExternalLookup,
          skipped: preview.skippedItems.length,
          hasPersonal: preview.hasPersonalData,
          seen: preview.watchStatusToAdd,
          ratings: preview.ratingsToAdd,
          ratingsUpdate: preview.ratingsToUpdate,
          reviews: preview.reviewsToAdd,
        }
      : null;

  return (
    <form onSubmit={handleSubmit} className="space-y-3 rounded-lg border border-purple-500/40 bg-[#090118] p-3 text-xs">
      <div className="flex items-center justify-between gap-2">
        <span className="truncate font-bold text-[#00E5FF]" title={file.name}>
          {file.name}
        </span>
        <button
          type="button"
          onClick={onReset}
          className="shrink-0 text-[11px] font-bold text-purple-300 hover:text-white"
        >
          {t('common.cancel')}
        </button>
      </div>

      {error && <ErrorBanner message={error} onDismiss={() => setError(null)} compact />}

      {completedImdbReport && (
        <div
          role="status"
          className="space-y-1 rounded border border-[#39FF14]/70 bg-[#07240D] px-3 py-2 text-xs text-[#39FF14]"
        >
          <div className="flex items-center gap-1.5 font-bold">
            <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span>{t('account.imdbImportSuccess')}</span>
          </div>
          <p className="text-[11px] text-green-200/90">
            {t('account.imdbRatingsSummary', {
              seen: completedImdbReport.watchStatusToAdd,
              added: completedImdbReport.ratingsToAdd,
              updated: completedImdbReport.ratingsToUpdate,
              reviews: completedImdbReport.reviewsToAdd,
              dupes: completedImdbReport.reviewsSkippedAsDuplicate,
            })}
          </p>
        </div>
      )}

      {completedWatchlistName && (
        <div
          role="status"
          className="flex items-center gap-1.5 rounded border border-[#39FF14]/70 bg-[#07240D] px-3 py-2 text-xs font-bold text-[#39FF14]"
        >
          <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>{t('import.watchlistSuccess', { name: completedWatchlistName })}</span>
        </div>
      )}

      {loadingPreview && (
        <p className="text-[11px] text-purple-200/75">{t('import.readingFile')}</p>
      )}

      {activeRowsSummary && (
        <>
          {isImdb && onImportWatchlist && (
            <label className="flex items-center gap-2 rounded border border-purple-500/35 bg-[#14062B]/60 p-2 text-[11px] text-purple-100 cursor-pointer">
              <input
                type="checkbox"
                checked={saveAsWatchlist}
                onChange={(e) => {
                  const next = e.target.checked;
                  setSaveAsWatchlist(next);
                  void loadPreview(file, next, applyPersonalData, overwriteConflicts);
                }}
                className="h-3.5 w-3.5 accent-[#00E5FF]"
              />
              <span className="font-bold">{t('import.saveAsWatchlistLabel')}</span>
            </label>
          )}

          {saveAsWatchlist && (
            <label className="block space-y-1">
              <span className="text-[11px] font-bold text-purple-200">{t('account.letterboxdWatchlistNameLabel')}</span>
              <input
                type="text"
                required
                maxLength={100}
                value={watchlistName}
                onChange={(e) => setWatchlistName(e.target.value)}
                aria-label="New watchlist name"
                className="w-full rounded border border-purple-500/45 bg-[#14062B] px-2.5 py-1.5 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
              />
            </label>
          )}

          <div className="space-y-1 text-[11px] text-purple-100/90">
            <p>
              {t('account.imdbRowsSummary', {
                total: activeRowsSummary.total,
                matched: activeRowsSummary.matched,
                lookup: activeRowsSummary.lookup,
              })}
            </p>
            {activeRowsSummary.hasPersonal && (
              <p>
                {t('account.imdbRatingsSummary', {
                  seen: activeRowsSummary.seen,
                  added: activeRowsSummary.ratings,
                  updated: activeRowsSummary.ratingsUpdate,
                  reviews: activeRowsSummary.reviews,
                  dupes: 0,
                })}
              </p>
            )}
          </div>

          {activeRowsSummary.hasPersonal && saveAsWatchlist && (
            <label className="flex items-center gap-2 rounded border border-purple-500/35 bg-[#14062B]/60 p-2 text-[11px] text-purple-100 cursor-pointer">
              <input
                type="checkbox"
                checked={applyPersonalData}
                onChange={(e) => {
                  const next = e.target.checked;
                  setApplyPersonalData(next);
                  void loadPreview(file, saveAsWatchlist, next, overwriteConflicts);
                }}
                className="h-3.5 w-3.5 accent-[#39FF14]"
              />
              <span>{t('import.applyPersonalDataLabel')}</span>
            </label>
          )}

          {(activeRowsSummary.hasPersonal && (applyPersonalData || !saveAsWatchlist)) && (
            <label className="flex items-center gap-2 rounded border border-purple-500/35 bg-[#14062B]/60 p-2 text-[11px] text-purple-100 cursor-pointer">
              <input
                type="checkbox"
                checked={overwriteConflicts}
                onChange={(e) => {
                  const next = e.target.checked;
                  setOverwriteConflicts(next);
                  void loadPreview(file, saveAsWatchlist, applyPersonalData, next);
                }}
                className="h-3.5 w-3.5 accent-[#FFE600]"
              />
              <span className="font-bold">{t('account.imdbOverwriteLabel')}</span>
            </label>
          )}

          {activeRowsSummary.skipped > 0 && (
            <div className="flex items-start gap-1.5 rounded border border-amber-400/50 bg-amber-950/30 px-2.5 py-2 text-[11px] text-amber-200">
              <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-300" aria-hidden="true" />
              <span>{t('account.imdbSkippedSummary', { count: activeRowsSummary.skipped })}</span>
            </div>
          )}

          <div className="flex items-center gap-2 pt-1">
            <button
              type="submit"
              disabled={importing || loadingPreview || (saveAsWatchlist && !watchlistName.trim())}
              className="flex-1 rounded border-2 border-[#39FF14] bg-[#39FF14]/15 px-3 py-1.5 text-xs font-extrabold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118] disabled:opacity-50"
            >
              {t('import.confirmCsvButton')}
            </button>
          </div>
        </>
      )}
    </form>
  );
}

export function ImportModal({
  initialTab = 'letterboxd',
  apiClient = api,
  onImportWatchlist,
  onAccountRestored,
  onClose,
}: ImportModalProps) {
  const { t } = useI18n();
  const [activeTab, setActiveTab] = useState<ImportSourceTab>(initialTab);
  const [letterboxdCsvFile, setLetterboxdCsvFile] = useState<File | null>(null);

  const imdbInputRef = useRef<HTMLInputElement | null>(null);
  const [imdbFile, setImdbFile] = useState<File | null>(null);

  const androllingInputRef = useRef<HTMLInputElement | null>(null);
  const [androllingCsvFile, setAndrollingCsvFile] = useState<File | null>(null);
  const [backupFile, setBackupFile] = useState<File | null>(null);
  const [backupOverwrite, setBackupOverwrite] = useState(false);
  const [backupPreview, setBackupPreview] = useState<AccountImportReportResponse | null>(null);
  const [backupResult, setBackupResult] = useState<AccountImportReportResponse | null>(null);
  const [backupError, setBackupError] = useState<string | null>(null);
  const [previewingBackup, setPreviewingBackup] = useState(false);
  const [applyingBackup, setApplyingBackup] = useState(false);

  const runBackupPreview = async (file: File, overwrite: boolean) => {
    setBackupError(null);
    setBackupResult(null);
    setPreviewingBackup(true);
    try {
      const report = await apiClient.previewAccountImport(file, overwrite);
      setBackupPreview(report);
    } catch (err: unknown) {
      setBackupError(getErrorMessage(err));
      setBackupPreview(null);
      setBackupFile(null);
    } finally {
      setPreviewingBackup(false);
    }
  };

  const handleAndrollingFile = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0] ?? null;
    e.target.value = '';
    if (!file) return;
    if (file.name.toLowerCase().endsWith('.csv')) {
      setBackupFile(null);
      setBackupPreview(null);
      setBackupResult(null);
      setBackupError(null);
      setAndrollingCsvFile(file);
      return;
    }
    setAndrollingCsvFile(null);
    setBackupFile(file);
    void runBackupPreview(file, backupOverwrite);
  };

  const handleConfirmBackup = async () => {
    if (!backupFile || applyingBackup) return;
    setBackupError(null);
    setApplyingBackup(true);
    try {
      const report = await apiClient.importAccountBackup(backupFile, backupOverwrite);
      setBackupResult(report);
      setBackupPreview(null);
      setBackupFile(null);
      await onAccountRestored?.();
    } catch (err: unknown) {
      setBackupError(getErrorMessage(err));
    } finally {
      setApplyingBackup(false);
    }
  };

  const handleImdbFile = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0] ?? null;
    e.target.value = '';
    if (!file) return;
    setImdbFile(file);
  };

  return (
    <Modal
      titleId="import-modal-title"
      onClose={onClose}
      wrapperClassName="w-full max-w-xl"
      panelClassName="neo-panel-purple max-h-[88dvh] w-full !p-4 sm:!p-5 text-white flex flex-col"
    >
      <div className="flex items-center justify-between gap-3 border-b border-purple-500/35 pb-3">
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={onClose}
            aria-label={t('common.back')}
            className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-purple-500/40 bg-[#090118]/90 text-purple-100 transition active:scale-95 hover:border-[#00E5FF] hover:text-white sm:hidden"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          </button>
          <Upload className="h-4 w-4 text-[#00E5FF]" aria-hidden="true" />
          <h2 id="import-modal-title" className="font-display text-base font-bold text-[#00E5FF]">
            {t('import.modalTitle')}
          </h2>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label={t('common.close')}
          className="hidden sm:inline-flex rounded border border-purple-500/40 p-1 text-purple-200 hover:border-[#FF2E54] hover:text-[#FF2E54]"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      <div className="mt-3 grid grid-cols-3 gap-1.5 rounded-lg border border-purple-500/30 bg-[#090118] p-1 text-xs font-bold">
        {(
          [
            { id: 'letterboxd', label: 'Letterboxd', Icon: Film },
            { id: 'imdb', label: 'IMDb', Icon: FolderOpen },
            { id: 'androlling', label: 'And... Rolling!', Icon: Sparkles },
          ] as const
        ).map(({ id, label, Icon }) => {
          const active = activeTab === id;
          return (
            <button
              key={id}
              type="button"
              onClick={() => setActiveTab(id)}
              className={`inline-flex items-center justify-center gap-1.5 rounded-md px-2 py-2 transition ${
                active
                  ? 'bg-[#00E5FF]/20 text-[#00E5FF] border border-[#00E5FF]/60'
                  : 'text-purple-200/75 hover:bg-purple-500/15 hover:text-white border border-transparent'
              }`}
            >
              <Icon className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span className="truncate">{label}</span>
            </button>
          );
        })}
      </div>

      <div className="scrollbar-none mt-4 flex-1 overflow-y-auto pr-0.5 space-y-3">
        {activeTab === 'letterboxd' && (
          <div className="space-y-3">
            <LetterboxdImportSection
              apiClient={apiClient}
              onImportCompleted={onAccountRestored}
              onCsvFileSelected={(file) => setLetterboxdCsvFile(file)}
            />
            {letterboxdCsvFile && (
              <CsvImportFlow
                key={`lb:${letterboxdCsvFile.name}:${letterboxdCsvFile.size}:${letterboxdCsvFile.lastModified}`}
                source="letterboxd"
                file={letterboxdCsvFile}
                apiClient={apiClient}
                onImportWatchlist={onImportWatchlist}
                onAccountRestored={onAccountRestored}
                onReset={() => setLetterboxdCsvFile(null)}
              />
            )}
          </div>
        )}

        {activeTab === 'imdb' && (
          <div className="space-y-3">
            <p className="text-[11px] leading-relaxed text-purple-200/80">
              {t('import.imdbHint')}
            </p>
            <input
              ref={imdbInputRef}
              type="file"
              accept=".csv,text/csv"
              onChange={handleImdbFile}
              className="sr-only"
              aria-label={t('import.imdbButton')}
            />
            <button
              type="button"
              onClick={() => imdbInputRef.current?.click()}
              className="inline-flex w-full items-center justify-center gap-2 rounded border-2 border-[#FFE600]/65 bg-[#14062B] px-3 py-2 text-xs font-extrabold text-[#FFE600] transition hover:border-[#FFE600] hover:bg-[#FFE600]/15"
            >
              <Upload className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('import.imdbButton')}</span>
            </button>
            {imdbFile && (
              <CsvImportFlow
                key={`imdb:${imdbFile.name}:${imdbFile.size}:${imdbFile.lastModified}`}
                source="imdb"
                file={imdbFile}
                apiClient={apiClient}
                onImportWatchlist={onImportWatchlist}
                onAccountRestored={onAccountRestored}
                onReset={() => setImdbFile(null)}
              />
            )}
          </div>
        )}

        {activeTab === 'androlling' && (
          <div className="space-y-3">
            <p className="text-[11px] leading-relaxed text-purple-200/80">
              {t('import.androllingHint')}
            </p>
            <input
              ref={androllingInputRef}
              type="file"
              accept=".json,.csv,application/json,text/csv"
              onChange={handleAndrollingFile}
              className="sr-only"
              aria-label={t('import.androllingButton')}
            />
            <button
              type="button"
              onClick={() => androllingInputRef.current?.click()}
              disabled={previewingBackup || applyingBackup}
              className="inline-flex w-full items-center justify-center gap-2 rounded border-2 border-[#00E5FF]/60 bg-[#061326] px-3 py-2 text-xs font-extrabold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15 disabled:opacity-50"
            >
              <Upload className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('import.androllingButton')}</span>
            </button>

            {androllingCsvFile && (
              <CsvImportFlow
                key={`ar:${androllingCsvFile.name}:${androllingCsvFile.size}:${androllingCsvFile.lastModified}`}
                source="androlling"
                file={androllingCsvFile}
                apiClient={apiClient}
                onImportWatchlist={onImportWatchlist}
                onAccountRestored={onAccountRestored}
                onReset={() => setAndrollingCsvFile(null)}
              />
            )}

            {backupError && (
              <ErrorBanner message={backupError} onDismiss={() => setBackupError(null)} compact />
            )}

            {backupResult && (
              <div
                role="status"
                className="space-y-1.5 rounded border border-[#39FF14]/70 bg-[#07240D] px-3 py-2.5 text-xs text-[#39FF14]"
              >
                <div className="flex items-center gap-1.5 font-bold">
                  <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                  <span>{t('account.importSuccess')}</span>
                </div>
                <p className="text-[11px] text-green-200/90">
                  {t('account.importWatchlistsSummary', {
                    create: backupResult.watchlistsToCreate,
                    merge: backupResult.watchlistsToMerge,
                    overwrite: backupResult.watchlistsToOverwrite,
                  })}
                </p>
                <p className="text-[11px] text-green-200/90">
                  {t('account.importRatingsReviewsSummary', {
                    ratingsAdded: backupResult.ratingsToAdd,
                    ratingsUpdated: backupResult.ratingsToUpdate,
                    reviewsAdded: backupResult.reviewsToAdd,
                    reviewsDupes: backupResult.reviewsSkippedAsDuplicate,
                  })}
                </p>
              </div>
            )}

            {backupPreview && (
              <div className="space-y-2.5 rounded-lg border border-[#00E5FF]/50 bg-[#090118] p-3 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-extrabold text-[#00E5FF]">{t('account.importPreviewTitle')}</span>
                  {backupFile && (
                    <span className="truncate text-[11px] text-purple-200/70" title={backupFile.name}>
                      {backupFile.name}
                    </span>
                  )}
                </div>

                <label className="flex items-start gap-2 rounded border border-purple-500/35 bg-[#14062B]/70 p-2 text-[11px] text-purple-100 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={backupOverwrite}
                    disabled={previewingBackup || applyingBackup}
                    onChange={(e) => {
                      const next = e.target.checked;
                      setBackupOverwrite(next);
                      if (backupFile) void runBackupPreview(backupFile, next);
                    }}
                    className="mt-0.5 h-3.5 w-3.5 rounded border-purple-400 bg-[#090118] accent-[#00E5FF]"
                  />
                  <span className="space-y-0.5">
                    <span className="block font-bold">{t('account.importOverwriteLabel')}</span>
                    <span className="block text-[10px] text-purple-200/70">{t('account.importOverwriteHint')}</span>
                  </span>
                </label>

                <ul className="space-y-1 text-[11px] text-purple-100/90">
                  <li>
                    {t('account.importWatchlistsSummary', {
                      create: backupPreview.watchlistsToCreate,
                      merge: backupPreview.watchlistsToMerge,
                      overwrite: backupPreview.watchlistsToOverwrite,
                    })}
                  </li>
                  <li>
                    {t('account.importProgressSummary', {
                      added: backupPreview.watchStatusToAdd,
                      updated: backupPreview.watchStatusToUpdate,
                    })}
                  </li>
                  <li>
                    {t('account.importRatingsReviewsSummary', {
                      ratingsAdded: backupPreview.ratingsToAdd,
                      ratingsUpdated: backupPreview.ratingsToUpdate,
                      reviewsAdded: backupPreview.reviewsToAdd,
                      reviewsDupes: backupPreview.reviewsSkippedAsDuplicate,
                    })}
                  </li>
                  <li>
                    {t('account.importExtrasSummary', {
                      subs: backupPreview.subscriptionsToAdd,
                      pins: backupPreview.pinsToAdd,
                      streaming: backupPreview.streamingSubscriptionsToAdd,
                      votes: backupPreview.tagVotesToApply,
                    })}
                  </li>
                </ul>

                {backupPreview.unresolvedTitles.length > 0 && (
                  <div className="flex items-start gap-1.5 rounded border border-amber-400/50 bg-amber-950/30 px-2.5 py-2 text-[11px] text-amber-200">
                    <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-amber-300" aria-hidden="true" />
                    <span>
                      {t('account.importUnresolvedWarning', { count: backupPreview.unresolvedTitles.length })}
                    </span>
                  </div>
                )}

                <div className="flex items-center gap-2 pt-1">
                  <button
                    type="button"
                    onClick={() => void handleConfirmBackup()}
                    disabled={previewingBackup || applyingBackup}
                    className="flex-1 rounded border-2 border-[#39FF14] bg-[#39FF14]/15 px-3 py-1.5 text-xs font-extrabold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118] disabled:opacity-50"
                  >
                    {t('account.importConfirmButton')}
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setBackupFile(null);
                      setBackupPreview(null);
                      setBackupError(null);
                    }}
                    disabled={applyingBackup}
                    className="rounded border border-purple-400/50 bg-[#14062B] px-3 py-1.5 text-xs font-bold text-purple-200 transition hover:border-purple-300 hover:text-white disabled:opacity-50"
                  >
                    {t('account.importCancelButton')}
                  </button>
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </Modal>
  );
}
