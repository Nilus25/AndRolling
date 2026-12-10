import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { ArrowLeft, Check, ChevronDown, Download, Globe, KeyRound, Projector, Search, Sparkles, Tv, Upload, X } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import type {
  QueryFlavor,
  UserSubscription,
  WatchProviderOption,
} from '../types/api';
import { MIN_PASSWORD_LENGTH } from '../utils/constants';
import { triggerBlobDownload } from '../utils/download';
import {
  readProjectorEnabled,
  subscribeProjectorEnabled,
  writeProjectorEnabled,
} from '../utils/displayPreferences';
import { getErrorMessage } from '../utils/errors';
import { QUERY_FLAVORS } from '../utils/query';
import {
  SUPPORTED_WATCH_REGIONS,
  detectBrowserWatchRegion,
  saveGuestSubscriptions,
  saveGuestWatchRegion,
} from '../utils/watchPreferences';
import { useI18n } from '../i18n';
import type { PwaState } from '../hooks/usePwa';
import { ErrorBanner } from './ui/ErrorBanner';
import { InstallAppAction } from './ui/InstallAppAction';
import { LocaleSwitcher } from './ui/LocaleSwitcher';
import { Modal } from './ui/Modal';

interface AccountModalProps {
  username: string;
  queryFlavor: QueryFlavor;
  isAdmin?: boolean;
  isGuest?: boolean;
  watchRegion?: string | null;
  subscriptions?: UserSubscription[];
  onFlavorUpdated: (next: QueryFlavor) => void;
  onWatchPreferencesUpdated?: (watchRegion: string | null, subscriptions: UserSubscription[]) => void;
  onOpenImport?: () => void;
  onOpenAdmin?: () => void;
  closeDisabled?: boolean;
  onClose: () => void;
  apiClient?: ApiClient;
  pwa?: Pick<PwaState, 'canInstall' | 'isStandalone' | 'showIosInstallTip' | 'promptInstall'>;
}

export function AccountModal({
  username,
  queryFlavor,
  isAdmin = false,
  isGuest = false,
  watchRegion = null,
  subscriptions = [],
  onFlavorUpdated,
  onWatchPreferencesUpdated,
  onOpenImport,
  onOpenAdmin,
  closeDisabled = false,
  onClose,
  apiClient = api,
  pwa,
}: AccountModalProps) {
  const { t, translateGenre, translateMediaType } = useI18n();
  const [selectedFlavor, setSelectedFlavor] = useState<QueryFlavor>(queryFlavor);
  const [projectorEnabled, setProjectorEnabled] = useState<boolean>(readProjectorEnabled);
  const [savingFlavor, setSavingFlavor] = useState(false);

  useEffect(() => subscribeProjectorEnabled(setProjectorEnabled), []);
  const [flavorError, setFlavorError] = useState<string | null>(null);
  const [flavorSaved, setFlavorSaved] = useState(false);

  const [selectedRegion, setSelectedRegion] = useState<string | null>(watchRegion ?? null);
  const effectiveRegion = selectedRegion ?? detectBrowserWatchRegion();
  const [browseRegion, setBrowseRegion] = useState<string>(effectiveRegion);
  const [selectedSubscriptions, setSelectedSubscriptions] = useState<UserSubscription[]>(subscriptions);

  const [prevQueryFlavor, setPrevQueryFlavor] = useState<QueryFlavor>(queryFlavor);
  if (queryFlavor !== prevQueryFlavor) {
    setPrevQueryFlavor(queryFlavor);
    setSelectedFlavor(queryFlavor);
  }

  const normalizedWatchRegionProp = watchRegion ?? null;
  const [prevWatchRegion, setPrevWatchRegion] = useState<string | null>(normalizedWatchRegionProp);
  if (normalizedWatchRegionProp !== prevWatchRegion) {
    setPrevWatchRegion(normalizedWatchRegionProp);
    setSelectedRegion(normalizedWatchRegionProp);
    setBrowseRegion(normalizedWatchRegionProp ?? detectBrowserWatchRegion());
  }

  const [prevSubscriptions, setPrevSubscriptions] = useState<UserSubscription[]>(subscriptions);
  if (subscriptions !== prevSubscriptions) {
    setPrevSubscriptions(subscriptions);
    setSelectedSubscriptions(subscriptions);
  }
  const [providerOptions, setProviderOptions] = useState<WatchProviderOption[]>([]);
  const [providerNameById, setProviderNameById] = useState<Record<number, string>>({});
  const [providerSearch, setProviderSearch] = useState('');
  const [savingWatchPrefs, setSavingWatchPrefs] = useState(false);
  const [watchPrefsSaved, setWatchPrefsSaved] = useState(false);
  const [watchPrefsError, setWatchPrefsError] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    apiClient
      .getWatchProviders(browseRegion, controller.signal)
      .then((list) => {
        if (!controller.signal.aborted) {
          setProviderOptions(list);
          setProviderNameById((prev) => {
            const next = { ...prev };
            for (const p of list) {
              next[p.providerId] = p.name;
            }
            return next;
          });
        }
      })
      .catch(() => {
        // Non-blocking: provider catalog may be empty before first TMDB sync
      });
    return () => controller.abort();
  }, [apiClient, browseRegion]);

  const filteredProviders = useMemo(() => {
    const q = providerSearch.trim().toLowerCase();
    if (!q) return providerOptions;
    return providerOptions.filter((p) => p.name.toLowerCase().includes(q));
  }, [providerOptions, providerSearch]);

  const featuredProviders = useMemo(
    () => filteredProviders.filter((p) => p.featured),
    [filteredProviders],
  );
  const otherProviders = useMemo(
    () => filteredProviders.filter((p) => !p.featured),
    [filteredProviders],
  );

  const handleChangeWatchRegion = async (nextRaw: string) => {
    const nextRegion = nextRaw === '' ? null : nextRaw;
    const prevRegion = selectedRegion;
    setSelectedRegion(nextRegion);
    setBrowseRegion(nextRegion ?? detectBrowserWatchRegion());
    setWatchPrefsError(null);
    setWatchPrefsSaved(false);
    if (isGuest) {
      saveGuestWatchRegion(nextRegion);
      onWatchPreferencesUpdated?.(nextRegion, selectedSubscriptions);
      setWatchPrefsSaved(true);
      return;
    }
    setSavingWatchPrefs(true);
    try {
      await apiClient.updatePreferences(undefined, nextRegion);
      onWatchPreferencesUpdated?.(nextRegion, selectedSubscriptions);
      setWatchPrefsSaved(true);
    } catch (err: unknown) {
      setSelectedRegion(prevRegion);
      setWatchPrefsError(getErrorMessage(err));
    } finally {
      setSavingWatchPrefs(false);
    }
  };

  const persistSubscriptions = async (nextSubs: UserSubscription[]) => {
    const prevSubs = selectedSubscriptions;
    setSelectedSubscriptions(nextSubs);
    setWatchPrefsError(null);
    setWatchPrefsSaved(false);
    if (isGuest) {
      saveGuestSubscriptions(nextSubs);
      onWatchPreferencesUpdated?.(selectedRegion, nextSubs);
      setWatchPrefsSaved(true);
      return;
    }
    setSavingWatchPrefs(true);
    try {
      await apiClient.updateSubscriptions(nextSubs);
      onWatchPreferencesUpdated?.(selectedRegion, nextSubs);
      setWatchPrefsSaved(true);
    } catch (err: unknown) {
      setSelectedSubscriptions(prevSubs);
      setWatchPrefsError(getErrorMessage(err));
    } finally {
      setSavingWatchPrefs(false);
    }
  };

  const handleToggleProvider = async (provider: WatchProviderOption, regionCode: string) => {
    const exists = selectedSubscriptions.some(
      (s) => s.providerId === provider.providerId && s.regionCode === regionCode,
    );
    const nextSubs = exists
      ? selectedSubscriptions.filter(
          (s) => !(s.providerId === provider.providerId && s.regionCode === regionCode),
        )
      : [
          ...selectedSubscriptions,
          { providerId: provider.providerId, regionCode, providerName: provider.name },
        ];
    await persistSubscriptions(nextSubs);
  };

  const handleRemoveSubscription = async (providerId: number, regionCode: string) => {
    const nextSubs = selectedSubscriptions.filter(
      (s) => !(s.providerId === providerId && s.regionCode === regionCode),
    );
    await persistSubscriptions(nextSubs);
  };

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [savingPassword, setSavingPassword] = useState(false);
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [passwordSuccess, setPasswordSuccess] = useState(false);

  const [exporting, setExporting] = useState(false);
  const [exportError, setExportError] = useState<string | null>(null);
  const [exportSuccess, setExportSuccess] = useState(false);

  const [showScrollCue, setShowScrollCue] = useState(false);
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const [showProvidersScrollCue, setShowProvidersScrollCue] = useState(false);
  const providersScrollRef = useRef<HTMLDivElement | null>(null);

  const hasOverflowBelow = (el: HTMLDivElement | null): boolean => {
    if (!el) return false;
    const canScroll = el.scrollHeight > el.clientHeight + 2;
    const atBottom = el.scrollTop + el.clientHeight >= el.scrollHeight - 8;
    return canScroll && !atBottom;
  };

  const updateScrollCue = useCallback(() => {
    setShowScrollCue(hasOverflowBelow(scrollRef.current));
  }, []);

  const updateProvidersScrollCue = useCallback(() => {
    setShowProvidersScrollCue(hasOverflowBelow(providersScrollRef.current));
  }, []);

  useEffect(() => {
    updateScrollCue();
    const el = scrollRef.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(() => {
      updateScrollCue();
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, [updateScrollCue]);

  useEffect(() => {
    updateProvidersScrollCue();
    const el = providersScrollRef.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(() => {
      updateProvidersScrollCue();
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, [updateProvidersScrollCue, filteredProviders.length, browseRegion]);

  const handleSelectFlavor = async (next: QueryFlavor) => {
    const previous = selectedFlavor;
    setSelectedFlavor(next);
    setFlavorError(null);
    setFlavorSaved(false);
    setSavingFlavor(true);
    try {
      const updated = await apiClient.updatePreferences(next);
      onFlavorUpdated(updated.queryFlavor);
      setFlavorSaved(true);
    } catch (err: unknown) {
      setSelectedFlavor(previous);
      setFlavorError(getErrorMessage(err));
    } finally {
      setSavingFlavor(false);
    }
  };

  const handleChangePassword = async (e: FormEvent) => {
    e.preventDefault();
    setPasswordError(null);
    setPasswordSuccess(false);

    if (newPassword.length < MIN_PASSWORD_LENGTH) {
      setPasswordError(`New password must be at least ${MIN_PASSWORD_LENGTH} characters.`);
      return;
    }
    if (newPassword !== confirmPassword) {
      setPasswordError('New password and confirmation do not match.');
      return;
    }
    if (newPassword === currentPassword) {
      setPasswordError('New password must be different from your current password.');
      return;
    }

    setSavingPassword(true);
    try {
      await apiClient.changePassword(currentPassword, newPassword);
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setPasswordSuccess(true);
    } catch (err: unknown) {
      setPasswordError(getErrorMessage(err));
    } finally {
      setSavingPassword(false);
    }
  };

  const handleExport = async () => {
    setExportError(null);
    setExportSuccess(false);
    setExporting(true);
    try {
      const { blob, filename } = await apiClient.fetchUserExport();
      triggerBlobDownload(blob, filename);
      setExportSuccess(true);
    } catch (err: unknown) {
      setExportError(getErrorMessage(err));
    } finally {
      setExporting(false);
    }
  };

  return (
    <Modal
      titleId="account-modal-title"
      onClose={onClose}
      closeDisabled={closeDisabled}
      wrapperClassName="w-full max-w-md"
      panelClassName="rounded-md border-2 border-[#00E5FF]/50 bg-[#0D0620] shadow-[0_0_28px_rgba(0,229,255,0.14)] w-full max-w-md max-h-[90dvh] sm:max-h-[85dvh] !p-4 sm:!p-5"
    >
      <div className="flex items-center justify-between gap-3 border-b border-purple-500/30 pb-3 sm:items-start">
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={onClose}
            aria-label={t('common.back')}
            className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-purple-400/40 bg-[#14062B] text-purple-100 transition active:scale-95 hover:border-[#00E5FF] hover:text-[#00E5FF] sm:hidden"
          >
            <ArrowLeft className="h-5 w-5" aria-hidden="true" />
          </button>
          <div>
            <h3 id="account-modal-title" className="font-display text-lg font-extrabold text-white">
              {t('account.title')}
            </h3>
            <p className="text-xs text-purple-200/75">
              {t('profile.signedInAs', { username })}
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label="Close settings"
          className="hidden sm:inline-flex rounded border border-purple-400/45 bg-[#14062B] p-1 text-purple-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54]"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>

      <div className="relative mt-4 flex min-h-0 flex-1 flex-col">
        <div
          ref={scrollRef}
          onScroll={updateScrollCue}
          className="scrollbar-none space-y-5 overflow-y-auto"
        >
          <section className="flex items-center justify-between gap-3 rounded-lg border border-purple-500/30 bg-[#090118]/75 p-4">
            <span className="text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
              {t('account.languageSection')}
            </span>
            <LocaleSwitcher direction="down" />
          </section>

          <section className="flex items-center justify-between gap-3 rounded-lg border border-purple-500/30 bg-[#090118]/75 p-4">
            <div className="min-w-0 space-y-0.5">
              <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
                <Projector className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                <span>{t('account.projectorTitle')}</span>
              </div>
              <p className="text-[11px] text-purple-200/70">
                {t('account.projectorDesc')}
              </p>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={projectorEnabled}
              aria-label={
                projectorEnabled
                  ? t('titleViewer.toggleProjectorOff')
                  : t('titleViewer.toggleProjectorOn')
              }
              onClick={() => {
                const next = !projectorEnabled;
                setProjectorEnabled(next);
                writeProjectorEnabled(next);
              }}
              className={`relative inline-flex h-5 w-9 shrink-0 items-center rounded-full border transition ${
                projectorEnabled
                  ? 'border-[#39FF14] bg-[#39FF14]/25'
                  : 'border-purple-400/50 bg-[#14062B]'
              }`}
            >
              <span
                className={`inline-block h-3.5 w-3.5 rounded-full transition-transform ${
                  projectorEnabled
                    ? 'translate-x-4 bg-[#39FF14]'
                    : 'translate-x-0.5 bg-purple-300/80'
                }`}
              />
            </button>
          </section>

        {pwa && <InstallAppAction pwa={pwa} variant="settings" />}

        {!isGuest && (
        <div className="space-y-2.5">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
              <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('account.flavorTitle')}</span>
            </div>
            {!savingFlavor && flavorSaved && (
              <span className="inline-flex items-center gap-1 text-[11px] font-bold text-[#39FF14]">
                <Check className="h-3 w-3" aria-hidden="true" />
                {t('account.saved')}
              </span>
            )}
          </div>
          <p className="text-xs text-purple-200/70">
            {t('account.flavorDesc')}
          </p>
          {flavorError && (
            <ErrorBanner message={flavorError} onDismiss={() => setFlavorError(null)} compact />
          )}
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
            {QUERY_FLAVORS.map((f) => {
              const active = selectedFlavor === f.id;
              return (
                <button
                  key={f.id}
                  type="button"
                  aria-pressed={active}
                  disabled={savingFlavor}
                  onClick={() => void handleSelectFlavor(f.id)}
                  className={`rounded border-2 p-2.5 text-left transition ${
                    active
                      ? 'border-[#00E5FF] bg-[#00E5FF]/12 shadow-[0_0_12px_rgba(0,229,255,0.18)]'
                      : 'border-purple-500/35 bg-[#090118] hover:border-[#00E5FF]/60'
                  }`}
                >
                  <div className="flex items-center justify-between gap-1">
                    <span className={`text-xs font-extrabold ${active ? 'text-[#00E5FF]' : 'text-white'}`}>
                      {f.name}
                    </span>
                    {active && <Check className="h-3.5 w-3.5 shrink-0 text-[#00E5FF]" aria-hidden="true" />}
                  </div>
                  <p className="mt-0.5 text-[10px] text-purple-200/65">
                    {t(
                      f.id === 'NETFLIX_AND_CHILL'
                        ? 'account.flavorTagline.netflix'
                        : f.id === 'MOVIE_GEEK'
                          ? 'account.flavorTagline.geek'
                          : f.id === 'CINEPHILE'
                            ? 'account.flavorTagline.cinephile'
                            : 'account.flavorTagline.vo',
                    )}
                  </p>
                  <p className="mt-1.5 font-mono text-[10px] font-bold text-cyan-100/80">
                    {translateMediaType('Movie')} {f.andLabel} {f.notLabel} {translateGenre('Romance')} {f.orLabel} TV
                  </p>
                </button>
              );
            })}
          </div>
        </div>
        )}

        <section className="space-y-3 border-t border-purple-500/30 pt-4">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
              <Tv className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('account.watchPrefsTitle')}</span>
            </div>
            {!savingWatchPrefs && watchPrefsSaved && (
              <span className="inline-flex items-center gap-1 text-[11px] font-bold text-[#39FF14]">
                <Check className="h-3 w-3" aria-hidden="true" />
                {t('account.saved')}
              </span>
            )}
          </div>

          {isGuest && (
            <p className="text-[11px] text-purple-200/70">
              {t('account.guestSettingsHint')}
            </p>
          )}

          {watchPrefsError && (
            <ErrorBanner message={watchPrefsError} onDismiss={() => setWatchPrefsError(null)} compact />
          )}

          <label className="flex items-center justify-between gap-3 rounded-lg border border-purple-500/30 bg-[#090118]/75 p-3 text-xs">
            <span className="inline-flex items-center gap-1.5 font-bold text-purple-100">
              <Globe className="h-3.5 w-3.5 text-[#00E5FF]" aria-hidden="true" />
              {t('account.watchRegionLabel')}
            </span>
            <select
              aria-label={t('account.watchRegionLabel')}
              value={selectedRegion ?? ''}
              disabled={savingWatchPrefs}
              onChange={(e) => void handleChangeWatchRegion(e.target.value)}
              className="rounded border border-[#00E5FF]/50 bg-[#14062B] px-2.5 py-1 font-mono text-xs font-bold text-[#00E5FF] focus:border-[#00E5FF] focus:outline-none"
            >
              <option value="">{t('account.watchRegionAuto')}</option>
              {SUPPORTED_WATCH_REGIONS.map((code) => (
                <option key={code} value={code}>
                  {code}
                </option>
              ))}
            </select>
          </label>

          <div className="space-y-2 rounded-lg border border-purple-500/30 bg-[#090118]/75 p-3">
            <div className="flex items-center justify-between gap-2">
              <span className="text-xs font-bold text-purple-100">
                {t('account.subscriptionsLabel')}
              </span>
              <span className="font-mono text-[10px] font-bold text-[#00E5FF]">
                {selectedSubscriptions.length}
              </span>
            </div>

            {selectedSubscriptions.length > 0 && (
              <div className="flex flex-wrap gap-1.5">
                {selectedSubscriptions.map((sub) => {
                  const name = sub.providerName ?? providerNameById[sub.providerId] ?? `#${sub.providerId}`;
                  return (
                    <button
                      key={`${sub.providerId}-${sub.regionCode}`}
                      type="button"
                      disabled={savingWatchPrefs}
                      aria-label={`${t('account.subscriptionsRemove')} ${name} ${sub.regionCode}`}
                      onClick={() => void handleRemoveSubscription(sub.providerId, sub.regionCode)}
                      className="inline-flex items-center gap-1 rounded-full border border-[#00E5FF] bg-[#00E5FF]/15 px-2.5 py-0.5 text-[11px] font-bold text-[#00E5FF] transition hover:border-[#FF2E54] hover:bg-[#FF2E54]/15 hover:text-[#FF6B8A]"
                    >
                      <span>{name}</span>
                      <span className="rounded bg-[#00E5FF]/20 px-1 font-mono text-[9px]">
                        {sub.regionCode}
                      </span>
                      <X className="h-3 w-3" aria-hidden="true" />
                    </button>
                  );
                })}
              </div>
            )}

            <div className="flex gap-2">
              <div className="relative flex-1">
                <Search
                  className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-purple-300/60"
                  aria-hidden="true"
                />
                <input
                  type="search"
                  aria-label={t('account.subscriptionsSearchPlaceholder')}
                  placeholder={t('account.subscriptionsSearchPlaceholder')}
                  value={providerSearch}
                  onChange={(e) => setProviderSearch(e.target.value)}
                  className="w-full rounded border border-purple-500/45 bg-[#14062B] py-1.5 pl-8 pr-2.5 text-xs text-white placeholder-purple-300/45 focus:border-[#00E5FF] focus:outline-none"
                />
              </div>
              <div className="relative shrink-0">
                <select
                  aria-label={t('account.subscriptionsBrowseRegion')}
                  value={browseRegion}
                  onChange={(e) => setBrowseRegion(e.target.value)}
                  className="appearance-none rounded border border-purple-500/45 bg-[#14062B] py-1.5 pl-2.5 pr-7 font-mono text-xs font-bold text-[#00E5FF] focus:border-[#00E5FF] focus:outline-none"
                >
                  {SUPPORTED_WATCH_REGIONS.map((code) => (
                    <option key={code} value={code}>
                      {code}
                    </option>
                  ))}
                </select>
                <ChevronDown
                  className="pointer-events-none absolute right-2 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-[#00E5FF]"
                  aria-hidden="true"
                />
              </div>
            </div>

            {filteredProviders.length === 0 ? (
              <p className="py-2 text-center text-[11px] text-purple-200/60">
                {t('account.subscriptionsEmpty')}
              </p>
            ) : (
              <div className="relative">
                <div
                  ref={providersScrollRef}
                  onScroll={updateProvidersScrollCue}
                  className="scrollbar-none max-h-48 space-y-2.5 overflow-y-auto"
                >
                {featuredProviders.length > 0 && (
                  <div className="space-y-1.5">
                    <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-[#00E5FF]/85">
                      {t('account.subscriptionsFeatured', { region: browseRegion })}
                    </p>
                    <div className="flex flex-wrap gap-1.5">
                      {featuredProviders.map((provider) => {
                        const active = selectedSubscriptions.some(
                          (s) => s.providerId === provider.providerId && s.regionCode === browseRegion,
                        );
                        return (
                          <button
                            key={provider.providerId}
                            type="button"
                            aria-pressed={active}
                            disabled={savingWatchPrefs}
                            onClick={() => void handleToggleProvider(provider, browseRegion)}
                            className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-bold transition ${
                              active
                                ? 'border border-[#00E5FF] bg-[#00E5FF]/20 text-[#00E5FF]'
                                : 'border border-purple-500/40 bg-[#14062B] text-purple-100 hover:border-[#00E5FF]/60'
                            }`}
                          >
                            {active && <Check className="h-3 w-3" aria-hidden="true" />}
                            <span>{provider.name}</span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                )}

                {otherProviders.length > 0 && (
                  <div className="space-y-1.5">
                    <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-purple-300/70">
                      {t('account.subscriptionsAll')}
                    </p>
                    <div className="flex flex-wrap gap-1.5">
                      {otherProviders.map((provider) => {
                        const active = selectedSubscriptions.some(
                          (s) => s.providerId === provider.providerId && s.regionCode === browseRegion,
                        );
                        return (
                          <button
                            key={provider.providerId}
                            type="button"
                            aria-pressed={active}
                            disabled={savingWatchPrefs}
                            onClick={() => void handleToggleProvider(provider, browseRegion)}
                            className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-bold transition ${
                              active
                                ? 'border border-[#00E5FF] bg-[#00E5FF]/20 text-[#00E5FF]'
                                : 'border border-purple-500/40 bg-[#14062B] text-purple-200 hover:border-[#00E5FF]/60'
                            }`}
                          >
                            {active && <Check className="h-3 w-3" aria-hidden="true" />}
                            <span>{provider.name}</span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                )}
                </div>
                {showProvidersScrollCue && (
                  <div
                    aria-hidden="true"
                    className="pointer-events-none absolute inset-x-0 bottom-0 flex h-8 items-end justify-center bg-gradient-to-t from-[#090118] via-[#090118]/80 to-transparent pb-0.5"
                  >
                    <ChevronDown className="h-3.5 w-3.5 animate-bounce text-[#00E5FF]" />
                  </div>
                )}
              </div>
            )}
          </div>
        </section>

        {!isGuest && (
        <>
        <form onSubmit={handleChangePassword} className="border-t border-purple-500/30 pt-4 space-y-3">
          <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
            <KeyRound className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t('account.changePassword')}</span>
          </div>

          {passwordError && (
            <ErrorBanner message={passwordError} onDismiss={() => setPasswordError(null)} compact />
          )}
          {passwordSuccess && (
            <div
              role="status"
              className="flex items-center gap-1.5 rounded border border-[#39FF14]/70 bg-[#07240D] px-3 py-2 text-xs font-semibold text-[#39FF14]"
            >
              <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>{t('account.passwordUpdated')}</span>
            </div>
          )}

          <div className="space-y-2 text-xs">
            <label className="block space-y-1">
              <span className="font-semibold text-purple-200/80">{t('account.currentPassword')}</span>
              <input
                type="password"
                required
                autoComplete="current-password"
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                className="w-full rounded border border-purple-500/40 bg-[#090118] px-3 py-2 text-white outline-none focus:border-[#00E5FF]"
              />
            </label>

            <label className="block space-y-1">
              <span className="font-semibold text-purple-200/80">{t('account.newPassword')}</span>
              <input
                type="password"
                required
                minLength={MIN_PASSWORD_LENGTH}
                autoComplete="new-password"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                placeholder={t('auth.passwordHint', { min: MIN_PASSWORD_LENGTH })}
                className="w-full rounded border border-purple-500/40 bg-[#090118] px-3 py-2 text-white placeholder-purple-300/35 outline-none focus:border-[#00E5FF]"
              />
            </label>

            <label className="block space-y-1">
              <span className="font-semibold text-purple-200/80">{t('account.confirmNewPassword')}</span>
              <input
                type="password"
                required
                minLength={MIN_PASSWORD_LENGTH}
                autoComplete="new-password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                className="w-full rounded border border-purple-500/40 bg-[#090118] px-3 py-2 text-white outline-none focus:border-[#00E5FF]"
              />
            </label>
          </div>

          <button
            type="submit"
            disabled={savingPassword}
            className="w-full rounded border-2 border-[#00E5FF] bg-[#00E5FF]/15 px-3 py-2 text-xs font-extrabold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#090118] disabled:opacity-50"
          >
            {t('account.updatePassword')}
          </button>
        </form>

        <div className="border-t border-purple-500/30 pt-4 space-y-2.5">
          <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t('account.exportTitle')}</span>
          </div>
          <p className="text-xs text-purple-200/70">
            {t('account.exportDesc')}
          </p>

          {exportError && (
            <ErrorBanner message={exportError} onDismiss={() => setExportError(null)} compact />
          )}
          {exportSuccess && (
            <div
              role="status"
              className="flex items-center gap-1.5 rounded border border-[#39FF14]/70 bg-[#07240D] px-3 py-2 text-xs font-semibold text-[#39FF14]"
            >
              <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>{t('account.exportSuccess')}</span>
            </div>
          )}

          <button
            type="button"
            onClick={() => void handleExport()}
            disabled={exporting}
            className="inline-flex w-full items-center justify-center gap-2 rounded border-2 border-purple-400/50 bg-[#14062B] px-3 py-2 text-xs font-extrabold text-purple-100 transition hover:border-[#00E5FF] hover:text-[#00E5FF] disabled:opacity-50"
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t('account.exportButton')}</span>
          </button>

          {onOpenImport && (
            <button
              type="button"
              onClick={onOpenImport}
              className="inline-flex w-full items-center justify-center gap-2 rounded border-2 border-[#00E5FF]/65 bg-[#061326] px-3 py-2 text-xs font-extrabold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15"
            >
              <Upload className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('account.openImportButton')}</span>
            </button>
          )}
        </div>
        </>
        )}

        {isAdmin && onOpenAdmin && (
          <div className="border-t border-purple-500/30 pt-4">
            <button
              type="button"
              onClick={() => {
                onClose();
                onOpenAdmin();
              }}
              className="w-full rounded border-2 border-[#00E5FF]/60 bg-[#061326] px-3 py-2 text-xs font-extrabold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15"
            >
              {t('account.openAdmin')}
            </button>
          </div>
        )}
        </div>
        {showScrollCue && (
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-x-0 bottom-0 flex h-12 items-end justify-center bg-gradient-to-t from-[#0D0620] via-[#0D0620]/80 to-transparent pb-1"
          >
            <ChevronDown className="h-4 w-4 animate-bounce text-[#00E5FF]" />
          </div>
        )}
      </div>
    </Modal>
  );
}
