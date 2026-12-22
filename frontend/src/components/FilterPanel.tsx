import { memo, useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { ArrowLeft, ChevronDown, ChevronUp, EyeOff, Film, Play, RotateCcw, Search, SlidersHorizontal, Tv, X } from 'lucide-react';
import { useI18n } from '../i18n';
import type { FilterMetadata, FilterState, QueryFlavor } from '../types/api';
import { EMPTY_STRING_ARRAY, MIN_RELEASE_YEAR } from '../utils/constants';
import { countActiveFilters } from '../utils/filterCount';
import { formatCountryName, formatLanguageName } from '../utils/formatters';
import {
  formatOperatorLabel,
  getActiveTermsFromQuery,
  normalizeKey,
  toggleTermInQuery,
  type AutocompleteWatchlistOption,
} from '../utils/query';
import { QueryConstructor } from './QueryConstructor';
import { ClapperStripes } from './ui/ClapperStripes';
import { Modal } from './ui/Modal';

export interface FilterControlsProps {
  metadata: FilterMetadata | null;
  filter: FilterState;
  flavor: QueryFlavor;
  isGuest?: boolean;
  effectiveWatchRegion?: string;
  subscriptionCount?: number;
  availableWatchlists?: readonly AutocompleteWatchlistOption[];
  onOpenWatchSettings?: () => void;
  onChange: (next: FilterState) => void;
}

interface FilterPanelProps extends FilterControlsProps {
  defaultOpen?: boolean;
  candidateCount?: number;
  onReset: () => void;
}

function FadedScrollChips({ children, itemCount }: { children: ReactNode; itemCount: number }) {
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const [canScrollDown, setCanScrollDown] = useState(false);

  const updateScrollCue = useCallback(() => {
    const el = scrollRef.current;
    if (!el) return;
    setCanScrollDown(el.scrollHeight - el.scrollTop - el.clientHeight > 4);
  }, []);

  useEffect(() => {
    updateScrollCue();
  }, [itemCount, updateScrollCue]);

  useEffect(() => {
    const el = scrollRef.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(updateScrollCue);
    observer.observe(el);
    return () => observer.disconnect();
  }, [updateScrollCue]);

  const handleScrollDown = () => {
    const el = scrollRef.current;
    if (!el) return;
    if (typeof el.scrollBy === 'function') {
      el.scrollBy({ top: 48, behavior: 'smooth' });
    } else {
      el.scrollTop += 48;
    }
  };

  return (
    <div className="relative">
      <div
        ref={scrollRef}
        onScroll={updateScrollCue}
        className="scrollbar-none flex max-h-24 flex-wrap gap-1 overflow-y-auto pb-2"
      >
        {children}
      </div>
      {canScrollDown && (
        <>
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-x-0 bottom-0 h-7 bg-gradient-to-t from-[#120428] via-[#120428]/85 to-transparent"
          />
          <button
            type="button"
            aria-label="Scroll more"
            onClick={handleScrollDown}
            className="absolute bottom-0.5 left-1/2 -translate-x-1/2 rounded-full border border-purple-500/55 bg-[#120428]/90 p-0.5 text-purple-300 transition hover:border-[#D946EF] hover:text-[#D946EF]"
          >
            <ChevronDown className="h-3 w-3" aria-hidden="true" />
          </button>
        </>
      )}
    </div>
  );
}

export const FilterControls = memo(function FilterControls({
  metadata,
  filter,
  flavor,
  isGuest = false,
  effectiveWatchRegion = 'ES',
  subscriptionCount = 0,
  availableWatchlists,
  onOpenWatchSettings,
  onChange,
}: FilterControlsProps) {
  const { locale, t, translateGenre, translateMediaType } = useI18n();
  const [catalogOpen, setCatalogOpen] = useState(false);

  const originCountries = filter.originCountries ?? EMPTY_STRING_ARRAY;
  const certifications = filter.certifications ?? EMPTY_STRING_ARRAY;
  const originalLanguages = filter.originalLanguages ?? EMPTY_STRING_ARRAY;
  const seriesStatuses = filter.seriesStatuses ?? EMPTY_STRING_ARRAY;
  const includeLists = filter.includeLists ?? EMPTY_STRING_ARRAY;
  const excludeLists = filter.excludeLists ?? EMPTY_STRING_ARRAY;
  const excludeSequels = filter.excludeSequels ?? true;
  const onlyOnMySubscriptions = filter.onlyOnMySubscriptions ?? false;

  const crossListOptions = useMemo(() => {
    const items: { value: string; label: string }[] = [];
    const seenValues = new Set<string>();
    if (!isGuest) {
      const virtualOptions = [
        { value: 'watched', label: t('watchlist.virtualSeen') },
        { value: 'in-progress', label: t('watchlist.virtualInProgress') },
        { value: 'reviewed', label: t('watchlist.virtualReviewed') },
      ];
      for (const option of virtualOptions) {
        seenValues.add(option.value);
        items.push(option);
      }
    }
    for (const wl of availableWatchlists ?? []) {
      const value = wl.id ?? wl.name;
      if (!value || seenValues.has(value)) continue;
      seenValues.add(value);
      items.push({ value, label: wl.name });
    }
    return items;
  }, [availableWatchlists, isGuest, t]);

  const activeQueryTerms = useMemo(
    () => getActiveTermsFromQuery(filter.query, metadata),
    [filter.query, metadata],
  );

  const toggleArrayFilter = (
    key:
      | 'originCountries'
      | 'certifications'
      | 'originalLanguages'
      | 'seriesStatuses'
      | 'includeLists'
      | 'excludeLists',
    value: string,
  ) => {
    const current = filter[key] ?? EMPTY_STRING_ARRAY;
    const exists = current.includes(value);
    const next = exists ? current.filter((v) => v !== value) : [...current, value];
    if (key === 'includeLists' && !exists && excludeLists.includes(value)) {
      onChange({
        ...filter,
        includeLists: next,
        excludeLists: excludeLists.filter((v) => v !== value),
      });
      return;
    }
    if (key === 'excludeLists' && !exists && includeLists.includes(value)) {
      onChange({
        ...filter,
        excludeLists: next,
        includeLists: includeLists.filter((v) => v !== value),
      });
      return;
    }
    onChange({ ...filter, [key]: next });
  };

  const handleToggleChip = (label: string, kind: 'genre' | 'mediaType') => {
    const nextQuery = toggleTermInQuery(filter.query, label, kind, metadata, flavor);
    const nextGenres = kind === 'genre' ? filter.genres.filter((g) => g !== label) : filter.genres;
    const nextTypes = kind === 'mediaType' ? filter.mediaTypes.filter((t) => t !== label) : filter.mediaTypes;
    onChange({
      ...filter,
      genres: nextGenres,
      mediaTypes: nextTypes,
      query: nextQuery,
    });
  };

  return (
    <div className="space-y-4">
          <div className="flex flex-wrap items-center gap-2">
            {!isGuest && (
              <button
                type="button"
                aria-pressed={filter.excludeSeen}
                onClick={() => onChange({ ...filter, excludeSeen: !filter.excludeSeen })}
                className={`inline-flex items-center gap-1.5 rounded-full border-2 px-3 py-1 text-xs font-extrabold transition ${
                  filter.excludeSeen
                    ? 'border-[#39FF14] bg-[#39FF14]/15 text-[#39FF14] shadow-[0_0_12px_rgba(57,255,20,0.35)]'
                    : 'border-purple-500/60 bg-[#14062B] text-purple-200 hover:border-[#39FF14] hover:text-[#39FF14]'
                }`}
              >
                <EyeOff className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('filter.unseenOnly')}</span>
              </button>
            )}

            {!isGuest && (
              <button
                type="button"
                aria-pressed={filter.startedOnly}
                onClick={() => onChange({ ...filter, startedOnly: !filter.startedOnly })}
                className={`inline-flex items-center gap-1.5 rounded-full border-2 px-3 py-1 text-xs font-extrabold transition ${
                  filter.startedOnly
                    ? 'border-[#9B6BFF] bg-[#9B6BFF] text-[#090118] shadow-[0_0_12px_rgba(155,107,255,0.45)]'
                    : 'border-[#9B6BFF]/55 bg-[#14062B] text-[#C8B2FF] hover:border-[#9B6BFF] hover:text-[#9B6BFF]'
                }`}
              >
                <Play
                  className={`h-3 w-3 ${filter.startedOnly ? 'fill-[#090118]' : ''}`}
                  aria-hidden="true"
                />
                <span>{t('filter.startedOnly')}</span>
              </button>
            )}

            <button
              type="button"
              aria-pressed={excludeSequels}
              onClick={() => onChange({ ...filter, excludeSequels: !excludeSequels })}
              className={`inline-flex items-center gap-1.5 rounded-full border-2 px-3 py-1 text-xs font-extrabold transition ${
                excludeSequels
                  ? 'border-[#39FF14] bg-[#39FF14]/15 text-[#39FF14] shadow-[0_0_10px_rgba(57,255,20,0.3)]'
                  : 'border-purple-500/60 bg-[#14062B] text-purple-200 hover:border-[#39FF14] hover:text-[#39FF14]'
              }`}
            >
              <Film className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('filter.excludeSequels')}</span>
            </button>

            <div className="inline-flex items-center gap-1.5">
              <button
                type="button"
                aria-pressed={onlyOnMySubscriptions}
                onClick={() => onChange({ ...filter, onlyOnMySubscriptions: !onlyOnMySubscriptions })}
                className={`inline-flex items-center gap-1.5 rounded-full border-2 px-3 py-1 text-xs font-extrabold transition ${
                  onlyOnMySubscriptions
                    ? 'border-[#00E5FF] bg-[#00E5FF]/15 text-[#00E5FF] shadow-[0_0_10px_rgba(0,229,255,0.3)]'
                    : 'border-purple-500/60 bg-[#14062B] text-purple-200 hover:border-[#00E5FF] hover:text-[#00E5FF]'
                }`}
              >
                <Tv className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('filter.mySubscriptions')}</span>
                <span className="rounded bg-[#00E5FF]/20 px-1 font-mono text-[10px] text-[#00E5FF]">
                  {effectiveWatchRegion}
                </span>
              </button>
              {onOpenWatchSettings && (onlyOnMySubscriptions || subscriptionCount === 0) && (
                <button
                  type="button"
                  onClick={onOpenWatchSettings}
                  className="rounded-full border border-[#00E5FF]/45 bg-[#14062B] px-2.5 py-1 text-[11px] font-bold text-[#00E5FF] hover:border-[#00E5FF]"
                >
                  {t('filter.configureSubscriptions')}
                </button>
              )}
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
            <input
              type="number"
              aria-label="Minimum rating"
              step="0.1"
              min="0"
              max="10"
              placeholder={t('filter.minRating')}
              value={filter.minRating}
              onChange={(e) => onChange({ ...filter, minRating: e.target.value })}
              className="rounded border-2 border-[#FFE600]/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-[#FFE600] placeholder-purple-300/40 focus:border-[#FFE600] focus:outline-none"
            />
            <input
              type="number"
              aria-label="Maximum rating"
              step="0.1"
              min="0"
              max="10"
              placeholder={t('filter.maxRating')}
              value={filter.maxRating}
              onChange={(e) => onChange({ ...filter, maxRating: e.target.value })}
              className="rounded border-2 border-[#FFE600]/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-[#FFE600] placeholder-purple-300/40 focus:border-[#FFE600] focus:outline-none"
            />
            <input
              type="number"
              aria-label="Minimum release year"
              min={metadata?.minYear ?? MIN_RELEASE_YEAR}
              placeholder={t('filter.minYear')}
              value={filter.minYear}
              onChange={(e) => onChange({ ...filter, minYear: e.target.value })}
              className="rounded border-2 border-purple-500/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-purple-400 focus:outline-none"
            />
            <input
              type="number"
              aria-label="Maximum release year"
              min={metadata?.minYear ?? MIN_RELEASE_YEAR}
              placeholder={t('filter.maxYear')}
              value={filter.maxYear}
              onChange={(e) => onChange({ ...filter, maxYear: e.target.value })}
              className="rounded border-2 border-purple-500/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-purple-400 focus:outline-none"
            />
            <input
              type="number"
              aria-label="Minimum runtime in minutes"
              min="0"
              step="5"
              placeholder={t('filter.minRuntime')}
              value={filter.minRuntime}
              onChange={(e) => onChange({ ...filter, minRuntime: e.target.value })}
              className="rounded border-2 border-[#00E5FF]/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-[#00E5FF] placeholder-purple-300/40 focus:border-[#00E5FF] focus:outline-none"
            />
            <input
              type="number"
              aria-label="Maximum runtime in minutes"
              min="0"
              step="5"
              placeholder={t('filter.maxRuntime')}
              value={filter.maxRuntime}
              onChange={(e) => onChange({ ...filter, maxRuntime: e.target.value })}
              className="rounded border-2 border-[#00E5FF]/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-[#00E5FF] placeholder-purple-300/40 focus:border-[#00E5FF] focus:outline-none"
            />
            <input
              type="number"
              aria-label="Minimum vote count"
              min="0"
              step="1000"
              placeholder={t('filter.minVotes')}
              value={filter.minVotes}
              onChange={(e) => onChange({ ...filter, minVotes: e.target.value })}
              className="rounded border-2 border-purple-500/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-purple-400 focus:outline-none"
            />
            <input
              type="number"
              aria-label="Maximum vote count"
              min="0"
              step="1000"
              placeholder={t('filter.maxVotes')}
              value={filter.maxVotes}
              onChange={(e) => onChange({ ...filter, maxVotes: e.target.value })}
              className="rounded border-2 border-purple-500/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-purple-400 focus:outline-none"
            />
          </div>

          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-3.5 w-3.5 text-[#39FF14]" aria-hidden="true" />
            <input
              type="text"
              aria-label="Filter keywords"
              placeholder={t('filter.searchPlaceholder')}
              value={filter.keywords}
              onChange={(e) => onChange({ ...filter, keywords: e.target.value })}
              className="w-full rounded border-2 border-purple-500/50 bg-[#14062B] pl-9 pr-3 py-2 text-xs font-semibold text-[#39FF14] placeholder-purple-300/40 focus:border-[#39FF14] focus:outline-none"
            />
          </div>

          {metadata && (
            <>
              <div className="space-y-1.5">
                <div className="flex items-center justify-between">
                  <p className="font-display text-xs font-bold text-[#39FF14]">{t('filter.genresLabel')}</p>
                  <span className="text-[10px] font-semibold text-purple-300/55">
                    {t('filter.genresHint', { op: formatOperatorLabel('OR', flavor) })}
                  </span>
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {metadata.genres.map((g) => {
                    const active = filter.genres.includes(g) || activeQueryTerms.has(normalizeKey(g));
                    return (
                      <button
                        key={g}
                        type="button"
                        aria-pressed={active}
                        onClick={() => handleToggleChip(g, 'genre')}
                        className={`rounded-full px-3 py-1 text-xs font-extrabold transition ${
                          active
                            ? 'casino-chip-green'
                            : 'border-2 border-purple-500/40 bg-[#14062B] text-purple-100 hover:border-[#39FF14]'
                        }`}
                      >
                        {translateGenre(g)}
                      </button>
                    );
                  })}
                </div>
              </div>

              <div className="space-y-1.5">
                <p className="font-display text-xs font-bold text-[#FF5CA8]">{t('filter.mediaTypesLabel')}</p>
                <div className="flex flex-wrap gap-1.5">
                  {metadata.mediaTypes.map((mt) => {
                    const active = filter.mediaTypes.includes(mt) || activeQueryTerms.has(normalizeKey(mt));
                    return (
                      <button
                        key={mt}
                        type="button"
                        aria-pressed={active}
                        onClick={() => handleToggleChip(mt, 'mediaType')}
                        className={`rounded-full px-3 py-1 text-xs font-extrabold transition ${
                          active
                            ? 'casino-chip-pink'
                            : 'border-2 border-purple-500/40 bg-[#14062B] text-purple-100 hover:border-[#FF1E8A]'
                        }`}
                      >
                        {translateMediaType(mt)}
                      </button>
                    );
                  })}
                </div>
              </div>
            </>
          )}

          <div className="rounded border border-purple-500/45 bg-[#120428]">
            <button
              type="button"
              aria-expanded={catalogOpen}
              onClick={() => setCatalogOpen((v) => !v)}
              className="flex w-full items-center justify-between px-3 py-2 text-xs font-bold text-purple-200 hover:text-[#00E5FF]"
            >
              <span>{t('filter.catalogMetadataTitle')}</span>
              {catalogOpen ? (
                <ChevronUp className="h-3.5 w-3.5" aria-hidden="true" />
              ) : (
                <ChevronDown className="h-3.5 w-3.5" aria-hidden="true" />
              )}
            </button>
            {catalogOpen && (
              <div className="space-y-3 border-t border-purple-500/35 p-3">
                {metadata?.originCountries && metadata.originCountries.length > 0 && (
                  <div className="space-y-1">
                    <p className="font-display text-[11px] font-bold text-[#00E5FF]">
                      {t('filter.originCountries')}
                    </p>
                    <FadedScrollChips itemCount={metadata.originCountries.length}>
                      {metadata.originCountries.map((code) => {
                        const active = originCountries.includes(code);
                        const countryName = formatCountryName(code, locale);
                        const countryTooltip = countryName
                          ? t('titleViewer.tooltip.originCountryNamed', {
                              country: countryName,
                              code,
                            })
                          : t('titleViewer.tooltip.originCountry');
                        return (
                          <button
                            key={code}
                            type="button"
                            aria-pressed={active}
                            title={countryTooltip}
                            onClick={() => toggleArrayFilter('originCountries', code)}
                            className={`rounded-full px-2.5 py-0.5 font-mono text-[11px] font-bold transition ${
                              active
                                ? 'bg-[#00E5FF] text-[#090118]'
                                : 'border border-purple-500/40 bg-[#14062B] text-purple-200 hover:border-[#00E5FF]'
                            }`}
                          >
                            {code}
                          </button>
                        );
                      })}
                    </FadedScrollChips>
                  </div>
                )}

                {metadata?.originalLanguages && metadata.originalLanguages.length > 0 && (
                  <div className="space-y-1">
                    <p className="font-display text-[11px] font-bold text-[#00E5FF]">
                      {t('filter.originalLanguages')}
                    </p>
                    <FadedScrollChips itemCount={metadata.originalLanguages.length}>
                      {metadata.originalLanguages.map((lang) => {
                        const active = originalLanguages.includes(lang);
                        const languageName = formatLanguageName(lang, locale);
                        const languageTooltip = languageName
                          ? t('titleViewer.tooltip.originalLanguageNamed', {
                              language: languageName,
                              code: lang,
                            })
                          : t('titleViewer.tooltip.originalLanguage');
                        return (
                          <button
                            key={lang}
                            type="button"
                            aria-pressed={active}
                            title={languageTooltip}
                            onClick={() => toggleArrayFilter('originalLanguages', lang)}
                            className={`rounded-full px-2.5 py-0.5 font-mono text-[11px] font-bold uppercase transition ${
                              active
                                ? 'bg-[#00E5FF] text-[#090118]'
                                : 'border border-purple-500/40 bg-[#14062B] text-purple-200 hover:border-[#00E5FF]'
                            }`}
                          >
                            {lang}
                          </button>
                        );
                      })}
                    </FadedScrollChips>
                  </div>
                )}

                <div className="space-y-1">
                  <p className="font-display text-[11px] font-bold text-[#FFE600]">
                    {t('filter.certifications')}
                  </p>
                  <div className="flex flex-wrap gap-1">
                    {[
                      'Unrated',
                      'Other',
                      ...(metadata?.certifications ?? ['G', 'PG', 'PG-13', 'R', 'NC-17', 'TV-PG', 'TV-14', 'TV-MA']),
                    ]
                      .filter((v, idx, arr) => arr.indexOf(v) === idx)
                      .map((cert) => {
                        const active = certifications.includes(cert);
                        const label =
                          cert === 'Unrated'
                            ? t('filter.certUnrated')
                            : cert === 'Other'
                              ? t('filter.certOther')
                              : cert;
                        return (
                          <button
                            key={cert}
                            type="button"
                            aria-pressed={active}
                            onClick={() => toggleArrayFilter('certifications', cert)}
                            className={`rounded-full px-2.5 py-0.5 text-[11px] font-bold transition ${
                              active
                                ? 'bg-[#FFE600] text-[#090118]'
                                : 'border border-purple-500/40 bg-[#14062B] text-purple-200 hover:border-[#FFE600]'
                            }`}
                          >
                            {label}
                          </button>
                        );
                      })}
                  </div>
                </div>

                <div className="grid grid-cols-2 gap-2">
                  <input
                    type="number"
                    min="0"
                    aria-label={t('filter.minSeasons')}
                    placeholder={t('filter.minSeasons')}
                    value={filter.minSeasons ?? ''}
                    onChange={(e) => onChange({ ...filter, minSeasons: e.target.value })}
                    className="rounded border border-purple-500/45 bg-[#14062B] px-2.5 py-1.5 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-[#00E5FF] focus:outline-none"
                  />
                  <input
                    type="number"
                    min="0"
                    aria-label={t('filter.maxSeasons')}
                    placeholder={t('filter.maxSeasons')}
                    value={filter.maxSeasons ?? ''}
                    onChange={(e) => onChange({ ...filter, maxSeasons: e.target.value })}
                    className="rounded border border-purple-500/45 bg-[#14062B] px-2.5 py-1.5 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-[#00E5FF] focus:outline-none"
                  />
                </div>

                {metadata?.seriesStatuses && metadata.seriesStatuses.length > 0 && (
                  <div className="space-y-1">
                    <p className="font-display text-[11px] font-bold text-[#9B6BFF]">
                      {t('filter.seriesStatuses')}
                    </p>
                    <div className="flex flex-wrap gap-1">
                      {metadata.seriesStatuses.map((status) => {
                        const active = seriesStatuses.includes(status.toLowerCase());
                        return (
                          <button
                            key={status}
                            type="button"
                            aria-pressed={active}
                            onClick={() => toggleArrayFilter('seriesStatuses', status.toLowerCase())}
                            className={`rounded-full px-2.5 py-0.5 text-[11px] font-bold transition ${
                              active
                                ? 'bg-[#9B6BFF] text-[#090118]'
                                : 'border border-purple-500/40 bg-[#14062B] text-purple-200 hover:border-[#9B6BFF]'
                            }`}
                          >
                            {status}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                )}

                {crossListOptions.length > 0 && (
                  <div className="space-y-2 border-t border-purple-500/25 pt-2.5">
                    <p className="text-[11px] text-purple-200/70">{t('filter.crossListHint')}</p>
                    <div className="space-y-1">
                      <p className="font-display text-[11px] font-bold text-[#00E5FF]">
                        {t('filter.alsoInList')}
                      </p>
                      <FadedScrollChips itemCount={crossListOptions.length}>
                        {crossListOptions.map((opt) => {
                          const active = includeLists.includes(opt.value);
                          return (
                            <button
                              key={`inc:${opt.value}`}
                              type="button"
                              aria-pressed={active}
                              onClick={() => toggleArrayFilter('includeLists', opt.value)}
                              className={`rounded-full px-2.5 py-0.5 text-[11px] font-bold transition ${
                                active
                                  ? 'bg-[#00E5FF] text-[#090118]'
                                  : 'border border-purple-500/40 bg-[#14062B] text-purple-200 hover:border-[#00E5FF]'
                              }`}
                            >
                              {opt.label}
                            </button>
                          );
                        })}
                      </FadedScrollChips>
                    </div>
                    <div className="space-y-1">
                      <p className="font-display text-[11px] font-bold text-[#FF6B8A]">
                        {t('filter.excludeList')}
                      </p>
                      <FadedScrollChips itemCount={crossListOptions.length}>
                        {crossListOptions.map((opt) => {
                          const active = excludeLists.includes(opt.value);
                          return (
                            <button
                              key={`exc:${opt.value}`}
                              type="button"
                              aria-pressed={active}
                              onClick={() => toggleArrayFilter('excludeLists', opt.value)}
                              className={`rounded-full px-2.5 py-0.5 text-[11px] font-bold transition ${
                                active
                                  ? 'bg-[#FF2E54] text-white'
                                  : 'border border-purple-500/40 bg-[#14062B] text-purple-200 hover:border-[#FF2E54]'
                              }`}
                            >
                              {opt.label}
                            </button>
                          );
                        })}
                      </FadedScrollChips>
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>

          <QueryConstructor
            query={filter.query}
            metadata={metadata}
            flavor={flavor}
            isGuest={isGuest}
            availableWatchlists={availableWatchlists}
            onChange={(nextQuery) => onChange({ ...filter, query: nextQuery })}
          />
    </div>
  );
});

export const FilterPanel = memo(function FilterPanel({
  metadata,
  filter,
  flavor,
  isGuest = false,
  effectiveWatchRegion = 'ES',
  subscriptionCount = 0,
  availableWatchlists,
  defaultOpen = false,
  candidateCount,
  onOpenWatchSettings,
  onChange,
  onReset,
}: FilterPanelProps) {
  const { t, formatNumber } = useI18n();
  const [open, setOpen] = useState(defaultOpen);

  const excludeSequels = filter.excludeSequels ?? true;
  const activeCount = countActiveFilters(filter, isGuest);
  const hasAnyFilter = activeCount > 0 || (!isGuest && filter.excludeSeen) || !excludeSequels;

  return (
    <div>
      <div className="relative overflow-hidden flex min-h-[74px] flex-wrap items-center justify-between gap-2 border-b-2 border-[#D946EF]/35 bg-[#0D031F]/85 px-5 py-3">
        <ClapperStripes direction="bottom" />

        <div className="relative z-10 flex flex-wrap items-center gap-2">
          <button
            type="button"
            aria-expanded={open}
            onClick={() => setOpen(true)}
            className="inline-flex items-center gap-2 rounded border-2 border-purple-400 bg-[#090118] px-3.5 py-1.5 text-xs font-bold text-purple-200 transition hover:border-[#39FF14] hover:text-[#39FF14]"
          >
            <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t('filter.title')}</span>
            {activeCount > 0 && (
              <span className="rounded bg-[#39FF14] px-1.5 text-[11px] font-extrabold text-[#090118]">
                {activeCount}
              </span>
            )}
          </button>

          {!isGuest && (
            <button
              type="button"
              aria-pressed={filter.excludeSeen}
              onClick={() => onChange({ ...filter, excludeSeen: !filter.excludeSeen })}
              className={`inline-flex items-center gap-1.5 rounded border-2 px-3.5 py-1.5 text-xs font-bold transition ${
                filter.excludeSeen
                  ? 'border-[#39FF14] bg-[#39FF14]/15 text-[#39FF14] shadow-[0_0_12px_rgba(57,255,20,0.35)]'
                  : 'border-purple-500/60 bg-[#090118] text-purple-200 hover:border-[#39FF14] hover:text-[#39FF14]'
              }`}
            >
              <EyeOff className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('filter.unseenOnly')}</span>
            </button>
          )}
        </div>

        {hasAnyFilter && (
          <button
            type="button"
            onClick={onReset}
            className="relative z-10 inline-flex items-center gap-1 rounded border-2 border-[#FF2E54]/60 bg-[#FF2E54]/10 px-2.5 py-1.5 text-xs font-bold text-[#FF6B8A] hover:bg-[#FF2E54] hover:text-white"
          >
            <RotateCcw className="h-3 w-3" aria-hidden="true" />
            <span>{t('filter.reset')}</span>
          </button>
        )}
      </div>

      {open && (
        <Modal
          titleId="picker-filters-modal-title"
          onClose={() => setOpen(false)}
          wrapperClassName="w-full max-w-3xl"
          panelClassName="neo-panel-purple w-full max-w-3xl border-[#D946EF]/70 !p-0 overflow-hidden"
        >
          <div className="flex items-center justify-between gap-3 border-b border-purple-500/35 px-3.5 py-3 sm:px-5">
            <div className="flex items-center gap-2.5">
              <button
                type="button"
                onClick={() => setOpen(false)}
                aria-label={t('common.back')}
                className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-purple-400/35 bg-[#090118]/90 text-purple-100 transition active:scale-95 hover:border-[#00E5FF] hover:text-[#00E5FF] sm:hidden"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
              </button>
              <SlidersHorizontal className="hidden h-4 w-4 text-[#D946EF] sm:block" aria-hidden="true" />
              <h3 id="picker-filters-modal-title" className="text-base font-extrabold text-white">
                {t('filter.title')}
              </h3>
              {activeCount > 0 && (
                <span className="rounded bg-[#39FF14] px-1.5 py-0.5 text-[11px] font-extrabold text-[#090118]">
                  {activeCount}
                </span>
              )}
            </div>
            <div className="flex items-center gap-2">
              {hasAnyFilter && (
                <button
                  type="button"
                  onClick={onReset}
                  className="inline-flex items-center gap-1 rounded border border-[#FF2E54]/60 bg-[#FF2E54]/10 px-2.5 py-1 text-xs font-bold text-[#FF6B8A] transition hover:bg-[#FF2E54] hover:text-white"
                >
                  <RotateCcw className="h-3 w-3" aria-hidden="true" />
                  <span>{t('filter.reset')}</span>
                </button>
              )}
              <button
                type="button"
                onClick={() => setOpen(false)}
                aria-label={t('common.close')}
                className="hidden sm:inline-flex rounded-md border border-purple-400/30 p-1.5 text-purple-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54]"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          </div>

          <div className="scrollbar-none min-h-0 flex-1 overflow-y-auto p-3.5 sm:max-h-[70dvh] sm:p-5">
            <FilterControls
              metadata={metadata}
              filter={filter}
              flavor={flavor}
              isGuest={isGuest}
              effectiveWatchRegion={effectiveWatchRegion}
              subscriptionCount={subscriptionCount}
              availableWatchlists={availableWatchlists}
              onOpenWatchSettings={onOpenWatchSettings}
              onChange={onChange}
            />
          </div>

          <div className="flex items-center justify-between gap-3 border-t border-purple-500/30 bg-[#090118]/75 px-3.5 py-2.5 sm:px-5">
            <div className="text-xs font-semibold text-purple-200/85">
              {typeof candidateCount === 'number' && (
                <span>{t('filter.matchingCount', { count: formatNumber(candidateCount) })}</span>
              )}
            </div>
            <button
              type="button"
              onClick={() => setOpen(false)}
              className="rounded border-2 border-[#39FF14] bg-[#39FF14]/15 px-4 py-1.5 text-xs font-extrabold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118]"
            >
              {t('common.done')}
            </button>
          </div>
        </Modal>
      )}
    </div>
  );
});
