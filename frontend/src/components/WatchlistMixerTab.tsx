import { memo, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useVirtualizer } from '@tanstack/react-virtual';
import {
  ArrowLeftRight,
  Check,
  ChevronDown,
  Filter,
  Layers,
  Link2,
  Plus,
  Search,
  SlidersHorizontal,
  Sparkles,
  Star,
  Trash2,
  X,
} from 'lucide-react';
import { api, toFilterCriteriaRequest, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import { useScrollCue } from '../hooks/useScrollCue';
import type {
  CreateLiveWatchlistRequest,
  FilterMetadata,
  FilterState,
  LiveWatchlistOperator,
  PreviewMediaItemResponse,
  QueryFlavor,
  VirtualWatchlistKind,
  VirtualWatchlistResponse,
  WatchlistOperationApplyResponse,
  WatchlistOperationMode,
  WatchlistOperationPreviewResponse,
  WatchlistOperationRequest,
  WatchlistResponse,
} from '../types/api';
import type { AutocompleteWatchlistOption } from '../utils/query';
import { EMPTY_WATCHLISTS, VIRTUAL_OVERSCAN } from '../utils/constants';
import { getErrorMessage, isAbortError } from '../utils/errors';
import { countActiveFilters } from '../utils/filterCount';
import { FilterCriteriaModal } from './FilterCriteriaModal';
import { ScrollCue } from './ui/ScrollCue';

export interface WatchlistMixerPreset {
  mode: WatchlistOperationMode;
  sourceAId: string | null;
  autoPreview?: boolean;
}

interface WatchlistMixerTabProps {
  mineLists: WatchlistResponse[];
  sharedWithMeLists?: WatchlistResponse[];
  subscribedLists: WatchlistResponse[];
  officialLists: WatchlistResponse[];
  virtualLists: VirtualWatchlistResponse[];
  selectedWatchlistId: string | null;
  preset?: WatchlistMixerPreset | null;
  filter?: FilterState;
  quickSearch?: string;
  filterMetadata?: FilterMetadata | null;
  queryFlavor?: QueryFlavor;
  effectiveWatchRegion?: string;
  subscriptionCount?: number;
  availableWatchlists?: readonly AutocompleteWatchlistOption[];
  onFilterChange?: (next: FilterState) => void;
  onFilterReset?: () => void;
  onOpenWatchSettings?: () => void;
  onFiltersModalOpenChange?: (open: boolean) => void;
  onApplyOperation: (req: WatchlistOperationRequest) => Promise<WatchlistOperationApplyResponse | null>;
  onCreateLiveWatchlist?: (req: CreateLiveWatchlistRequest) => Promise<WatchlistResponse | null>;
  onAppliedClose?: () => void;
  apiClient?: ApiClient;
}

const MODES: { id: WatchlistOperationMode; labelKey: 'mixer.modeCopy' | 'mixer.modeUnion' | 'mixer.modeIntersection' | 'mixer.modeDifference' | 'mixer.modeFilterSlice' }[] = [
  { id: 'COPY', labelKey: 'mixer.modeCopy' },
  { id: 'UNION', labelKey: 'mixer.modeUnion' },
  { id: 'INTERSECTION', labelKey: 'mixer.modeIntersection' },
  { id: 'DIFFERENCE', labelKey: 'mixer.modeDifference' },
  { id: 'FILTER_SLICE', labelKey: 'mixer.modeFilterSlice' },
];

const MIXER_ROW_ESTIMATE_PX = 48;

interface MixerPreviewRowProps {
  item: PreviewMediaItemResponse;
  selectable: boolean;
  checked: boolean;
  onToggle: (id: string) => void;
}

const MixerPreviewRow = memo(function MixerPreviewRow({
  item,
  selectable,
  checked,
  onToggle,
}: MixerPreviewRowProps) {
  const { translateMediaType } = useI18n();
  return (
    <label
      className={`flex h-full items-center gap-2.5 rounded border px-2.5 py-1.5 text-xs transition ${
        selectable ? 'cursor-pointer' : 'cursor-default opacity-80'
      } ${
        checked && selectable
          ? 'border-[#39FF14]/45 bg-[#39FF14]/10 text-white'
          : 'border-purple-500/30 bg-[#090118]/85 text-purple-100/80'
      }`}
    >
      {selectable ? (
        <input
          type="checkbox"
          checked={checked}
          onChange={() => onToggle(item.id)}
          className="h-4 w-4 shrink-0 accent-[#39FF14]"
        />
      ) : (
        <Check className="h-3.5 w-3.5 shrink-0 text-purple-300/70" aria-hidden="true" />
      )}
      <span className="min-w-0 flex-1 truncate font-semibold text-white">{item.title}</span>
      <span className="shrink-0 font-mono text-[11px] text-purple-200/75">
        {item.releaseYear ?? '—'}
      </span>
      <span className="hidden shrink-0 rounded border border-purple-500/35 bg-[#14062B] px-1.5 py-0.5 text-[10px] text-purple-200 sm:inline">
        {translateMediaType(item.mediaType)}
      </span>
      {item.rating != null && (
        <span className="inline-flex shrink-0 items-center gap-0.5 font-mono text-[11px] font-bold text-[#FFE600]">
          <Star className="h-3 w-3 fill-[#FFE600] text-[#FFE600]" aria-hidden="true" />
          <span>{item.rating.toFixed(1)}</span>
        </span>
      )}
    </label>
  );
});

export function WatchlistMixerTab({
  mineLists,
  sharedWithMeLists = EMPTY_WATCHLISTS,
  subscribedLists,
  officialLists,
  virtualLists,
  selectedWatchlistId,
  preset,
  filter,
  quickSearch = '',
  filterMetadata = null,
  queryFlavor = 'NETFLIX_AND_CHILL',
  effectiveWatchRegion,
  subscriptionCount = 0,
  availableWatchlists,
  onFilterChange,
  onFilterReset,
  onOpenWatchSettings,
  onFiltersModalOpenChange,
  onApplyOperation,
  onCreateLiveWatchlist,
  onAppliedClose,
  apiClient = api,
}: WatchlistMixerTabProps) {
  const { t, translateMediaType, translateWatchlistName, formatNumber } = useI18n();

  const defaultSourceA =
    preset?.sourceAId ??
    selectedWatchlistId ??
    mineLists[0]?.id ??
    sharedWithMeLists[0]?.id ??
    officialLists[0]?.id ??
    virtualLists[0]?.id ??
    '';
  const defaultSourceB =
    mineLists.find((w) => w.id !== defaultSourceA)?.id ??
    sharedWithMeLists.find((w) => w.id !== defaultSourceA)?.id ??
    officialLists.find((w) => w.id !== defaultSourceA)?.id ??
    subscribedLists.find((w) => w.id !== defaultSourceA)?.id ??
    virtualLists.find((v) => v.id !== defaultSourceA)?.id ??
    '';

  const staticMineLists = useMemo(
    () => mineLists.filter((w) => !w.liveLinked),
    [mineLists],
  );
  const editableSharedTargets = useMemo(
    () => sharedWithMeLists.filter((w) => !w.official && !w.liveLinked && Boolean(w.canEdit)),
    [sharedWithMeLists],
  );
  const allEditableTargets = useMemo(
    () => [...staticMineLists, ...editableSharedTargets],
    [editableSharedTargets, staticMineLists],
  );

  const [mode, setMode] = useState<WatchlistOperationMode>(preset?.mode ?? 'COPY');
  const [sourceA, setSourceA] = useState<string>(defaultSourceA);
  const [sourceB, setSourceB] = useState<string>(defaultSourceB);
  const [extraLiveSources, setExtraLiveSources] = useState<string[]>([]);
  const [targetKind, setTargetKind] = useState<'new' | 'existing' | 'live'>('new');
  const [newWatchlistName, setNewWatchlistName] = useState<string>('');
  const [targetWatchlistId, setTargetWatchlistId] = useState<string>(
    staticMineLists[0]?.id ?? editableSharedTargets[0]?.id ?? '',
  );

  const [preview, setPreview] = useState<WatchlistOperationPreviewResponse | null>(null);
  const [previewTab, setPreviewTab] = useState<'new' | 'duplicates'>('new');
  const [previewFilter, setPreviewFilter] = useState<string>('');
  const [excludedIds, setExcludedIds] = useState<Set<string>>(() => new Set());
  const [previewLoading, setPreviewLoading] = useState<boolean>(false);
  const [applying, setApplying] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [filtersModalOpen, setFiltersModalOpen] = useState<boolean>(false);
  const previewAbortRef = useRef<AbortController | null>(null);
  const scrollParentRef = useRef<HTMLDivElement | null>(null);
  const autoPreviewRanRef = useRef<boolean>(false);
  const { atBottom, updateScrollCue, scheduleScrollCueUpdate } = useScrollCue({
    containerRef: scrollParentRef,
    minOverflowPx: 6,
  });

  const requiresSecondSource =
    mode === 'UNION' || mode === 'INTERSECTION' || mode === 'DIFFERENCE';
  const supportsLiveTarget = requiresSecondSource && Boolean(onCreateLiveWatchlist);
  const isLiveTarget = targetKind === 'live' && supportsLiveTarget;
  const maxLiveSources = mode === 'DIFFERENCE' ? 2 : 5;

  const liveSourceList = useMemo(() => {
    const base = [sourceA, sourceB];
    if (mode === 'DIFFERENCE') {
      return base;
    }
    return [...base, ...extraLiveSources].slice(0, maxLiveSources);
  }, [extraLiveSources, maxLiveSources, mode, sourceA, sourceB]);

  const liveSourceIdsSet = useMemo(() => {
    const nonEmpty = liveSourceList.filter((s) => s.length > 0);
    return new Set(nonEmpty);
  }, [liveSourceList]);

  const hasVirtualLiveSource = useMemo(
    () => liveSourceList.some((s) => s.startsWith('virtual:')),
    [liveSourceList],
  );

  const canCreateLive =
    isLiveTarget &&
    !applying &&
    newWatchlistName.trim().length > 0 &&
    liveSourceList.every((s) => s.length > 0) &&
    liveSourceIdsSet.size === liveSourceList.length &&
    liveSourceList.length >= 2 &&
    liveSourceList.length <= maxLiveSources;

  useEffect(() => {
    onFiltersModalOpenChange?.(filtersModalOpen);
  }, [filtersModalOpen, onFiltersModalOpenChange]);

  useEffect(() => {
    return () => {
      previewAbortRef.current?.abort();
      onFiltersModalOpenChange?.(false);
    };
  }, [onFiltersModalOpenChange]);

  useEffect(() => {
    if (!preset) return;
    setMode(preset.mode);
    if (preset.sourceAId) {
      setSourceA(preset.sourceAId);
    }
    autoPreviewRanRef.current = false;
  }, [preset]);

  useEffect(() => {
    if (targetKind === 'existing' && !targetWatchlistId && allEditableTargets.length > 0) {
      setTargetWatchlistId(allEditableTargets[0].id);
    }
  }, [allEditableTargets, targetKind, targetWatchlistId]);

  const virtualLabel = useCallback(
    (kind: VirtualWatchlistKind) => {
      if (kind === 'SEEN') return t('watchlist.virtualSeen');
      if (kind === 'IN_PROGRESS') return t('watchlist.virtualInProgress');
      return t('watchlist.virtualReviewed');
    },
    [t],
  );

  const buildPreviewPayload = useCallback((): WatchlistOperationRequest => {
    return {
      mode,
      sourceA,
      sourceB: requiresSecondSource ? sourceB : null,
      filter: mode === 'FILTER_SLICE' && filter ? toFilterCriteriaRequest(filter, quickSearch) : null,
      targetWatchlistId: targetKind === 'existing' ? targetWatchlistId || null : null,
      newWatchlistName: targetKind === 'new' ? newWatchlistName.trim() || null : null,
      excludedMediaIds: [],
    };
  }, [
    filter,
    mode,
    newWatchlistName,
    quickSearch,
    requiresSecondSource,
    sourceA,
    sourceB,
    targetKind,
    targetWatchlistId,
  ]);

  const runPreview = useCallback(async () => {
    if (!sourceA) return;
    if (requiresSecondSource && !sourceB) return;
    previewAbortRef.current?.abort();
    const controller = new AbortController();
    previewAbortRef.current = controller;
    setPreviewLoading(true);
    setError(null);
    try {
      const response = await apiClient.previewWatchlistOperation(
        buildPreviewPayload(),
        controller.signal,
      );
      if (controller.signal.aborted) return;
      setPreview(response);
      setExcludedIds(new Set());
      setPreviewTab('new');
      setPreviewFilter('');
    } catch (err: unknown) {
      if (!isAbortError(err) && !controller.signal.aborted) {
        setError(getErrorMessage(err));
      }
    } finally {
      if (previewAbortRef.current === controller) {
        previewAbortRef.current = null;
        setPreviewLoading(false);
      }
    }
  }, [apiClient, buildPreviewPayload, requiresSecondSource, sourceA, sourceB]);

  useEffect(() => {
    if (preset?.autoPreview && !autoPreviewRanRef.current && sourceA) {
      autoPreviewRanRef.current = true;
      void runPreview();
    }
  }, [preset, runPreview, sourceA]);

  const activeFilterCount = useMemo(() => {
    const base = filter ? countActiveFilters(filter, false) : 0;
    return base + (quickSearch.trim() ? 1 : 0);
  }, [filter, quickSearch]);

  const handleModeChange = (nextMode: WatchlistOperationMode) => {
    setMode(nextMode);
    if (nextMode !== 'UNION' && nextMode !== 'INTERSECTION' && nextMode !== 'DIFFERENCE') {
      if (targetKind === 'live') {
        setTargetKind('new');
      }
      setExtraLiveSources([]);
    } else if (nextMode === 'DIFFERENCE') {
      setExtraLiveSources([]);
    }
    setPreview(null);
    setExcludedIds(new Set());
    setError(null);
  };

  const handleSwapSources = () => {
    setSourceA(sourceB);
    setSourceB(sourceA);
    setPreview(null);
    setExcludedIds(new Set());
  };

  const toggleExcluded = useCallback((mediaId: string) => {
    setExcludedIds((prev) => {
      const next = new Set(prev);
      if (next.has(mediaId)) {
        next.delete(mediaId);
      } else {
        next.add(mediaId);
      }
      return next;
    });
  }, []);

  const displayedSourceItems = useMemo(() => {
    if (!preview) return [];
    return previewTab === 'new' ? preview.newItems : preview.duplicateItems;
  }, [preview, previewTab]);

  const filteredPreviewItems = useMemo(() => {
    const q = previewFilter.trim().toLowerCase();
    if (!q) return displayedSourceItems;
    return displayedSourceItems.filter(
      (item) =>
        item.title.toLowerCase().includes(q) ||
        translateMediaType(item.mediaType).toLowerCase().includes(q),
    );
  }, [displayedSourceItems, previewFilter, translateMediaType]);

  const selectedNewCount = useMemo(() => {
    if (!preview) return 0;
    let count = 0;
    for (const item of preview.newItems) {
      if (!excludedIds.has(item.id)) {
        count++;
      }
    }
    return count;
  }, [excludedIds, preview]);

  const selectAllVisible = () => {
    setExcludedIds((prev) => {
      const next = new Set(prev);
      for (const item of filteredPreviewItems) {
        next.delete(item.id);
      }
      return next;
    });
  };

  const deselectAllVisible = () => {
    setExcludedIds((prev) => {
      const next = new Set(prev);
      for (const item of filteredPreviewItems) {
        next.add(item.id);
      }
      return next;
    });
  };

  const observeElementRect = useCallback(
    (
      instance: { scrollElement: HTMLDivElement | null },
      cb: (rect: { width: number; height: number }) => void,
    ) => {
      const el = instance.scrollElement;
      if (!el) return;
      const emit = () => {
        const rect = el.getBoundingClientRect();
        cb(rect.height > 0 ? { width: rect.width, height: rect.height } : { width: 640, height: 280 });
      };
      emit();
      if (typeof ResizeObserver === 'undefined') {
        window.addEventListener('resize', emit);
        return () => window.removeEventListener('resize', emit);
      }
      const observer = new ResizeObserver(emit);
      observer.observe(el);
      return () => observer.disconnect();
    },
    [],
  );

  // oxlint-disable-next-line react/incompatible-library
  const rowVirtualizer = useVirtualizer({
    count: filteredPreviewItems.length,
    getScrollElement: () => scrollParentRef.current,
    estimateSize: () => MIXER_ROW_ESTIMATE_PX,
    overscan: VIRTUAL_OVERSCAN,
    observeElementRect,
  });

  useEffect(() => {
    updateScrollCue();
  }, [filteredPreviewItems.length, previewTab, updateScrollCue]);

  const canApply =
    Boolean(preview) &&
    !previewLoading &&
    !applying &&
    selectedNewCount > 0 &&
    (targetKind === 'new' ? newWatchlistName.trim().length > 0 : targetWatchlistId.length > 0);

  const handleApply = async () => {
    if (!canApply) return;
    setApplying(true);
    setError(null);
    try {
      const payload: WatchlistOperationRequest = {
        ...buildPreviewPayload(),
        excludedMediaIds: Array.from(excludedIds),
      };
      const applied = await onApplyOperation(payload);
      if (applied) {
        onAppliedClose?.();
      }
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setApplying(false);
    }
  };

  const handleCreateLive = async () => {
    if (!canCreateLive || !onCreateLiveWatchlist) return;
    setApplying(true);
    setError(null);
    try {
      const created = await onCreateLiveWatchlist({
        name: newWatchlistName.trim(),
        operator: mode as LiveWatchlistOperator,
        sources: liveSourceList,
      });
      if (created) {
        onAppliedClose?.();
      }
    } catch (err: unknown) {
      setError(getErrorMessage(err));
    } finally {
      setApplying(false);
    }
  };

  const renderSourceOptions = (excludeLive = false) => {
    const mineOptions = excludeLive ? mineLists.filter((w) => !w.liveLinked) : mineLists;
    const sharedOptions = excludeLive
      ? sharedWithMeLists.filter((w) => !w.liveLinked)
      : sharedWithMeLists;
    const subOptions = excludeLive ? subscribedLists.filter((w) => !w.liveLinked) : subscribedLists;
    const officialOptions = excludeLive
      ? officialLists.filter((w) => !w.liveLinked)
      : officialLists;
    return (
      <>
        <option value="">{t('mixer.selectSource')}</option>
        {mineOptions.length > 0 && (
          <optgroup label={t('mixer.groupMine')}>
            {mineOptions.map((list) => (
              <option key={list.id} value={list.id}>
                {list.name} ({formatNumber(list.itemCount)})
              </option>
            ))}
          </optgroup>
        )}
        {sharedOptions.length > 0 && (
          <optgroup label={t('mixer.groupSharedWithMe')}>
            {sharedOptions.map((list) => (
              <option key={list.id} value={list.id}>
                {list.name} ({list.ownerName} · {formatNumber(list.itemCount)})
              </option>
            ))}
          </optgroup>
        )}
        {subOptions.length > 0 && (
          <optgroup label={t('mixer.groupFollowed')}>
            {subOptions.map((list) => (
              <option key={list.id} value={list.id}>
                {list.name} ({formatNumber(list.itemCount)})
              </option>
            ))}
          </optgroup>
        )}
        {officialOptions.length > 0 && (
          <optgroup label={t('mixer.groupOfficial')}>
            {officialOptions.map((list) => (
              <option key={list.id} value={list.id}>
                {translateWatchlistName(list.name, true)} ({formatNumber(list.itemCount)})
              </option>
            ))}
          </optgroup>
        )}
        {virtualLists.length > 0 && (
          <optgroup label={t('mixer.groupVirtual')}>
            {virtualLists.map((list) => (
              <option key={list.id} value={list.id}>
                {virtualLabel(list.kind)} ({formatNumber(list.itemCount)})
              </option>
            ))}
          </optgroup>
        )}
      </>
    );
  };

  const modeHintKey =
    mode === 'COPY'
      ? 'mixer.modeCopyHint'
      : mode === 'UNION'
        ? 'mixer.modeUnionHint'
        : mode === 'INTERSECTION'
          ? 'mixer.modeIntersectionHint'
          : mode === 'DIFFERENCE'
            ? 'mixer.modeDifferenceHint'
            : 'mixer.modeFilterSliceHint';

  const showScrollCue = filteredPreviewItems.length > 0 && !atBottom;

  return (
    <div className="space-y-3 text-xs">
      <div className="flex flex-wrap gap-1.5" role="radiogroup" aria-label={t('library.tabMixer')}>
        {MODES.map((m) => {
          const active = mode === m.id;
          return (
            <button
              key={m.id}
              type="button"
              role="radio"
              aria-checked={active}
              onClick={() => handleModeChange(m.id)}
              className={`rounded border px-2.5 py-1.5 text-xs font-bold transition ${
                active
                  ? 'border-[#00E5FF] bg-[#00E5FF]/20 text-[#00E5FF]'
                  : 'border-pink-500/35 bg-[#090118] text-pink-200/85 hover:border-[#00E5FF]/60 hover:text-white'
              }`}
            >
              {t(m.labelKey)}
            </button>
          );
        })}
      </div>

      <p className="text-[11px] text-purple-200/80">{t(modeHintKey)}</p>

      <div className="grid gap-2.5 sm:grid-cols-2">
        <div>
          <label className="mb-1 block text-[11px] font-bold uppercase tracking-wider text-pink-200">
            {t('mixer.sourceALabel')}
          </label>
          <div className="relative">
            <select
              aria-label={t('mixer.sourceALabel')}
              value={sourceA}
              onChange={(e) => {
                setSourceA(e.target.value);
                setPreview(null);
                setExcludedIds(new Set());
              }}
              className="w-full appearance-none rounded border border-[#FF1E8A]/45 bg-[#090118] py-1.5 pl-2.5 pr-8 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
            >
              {renderSourceOptions(isLiveTarget)}
            </select>
            <ChevronDown
              className="pointer-events-none absolute right-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-pink-300"
              aria-hidden="true"
            />
          </div>
        </div>

        {requiresSecondSource ? (
          <div>
            <div className="mb-1 flex items-center justify-between">
              <label className="text-[11px] font-bold uppercase tracking-wider text-pink-200">
                {t('mixer.sourceBLabel')}
              </label>
              {mode === 'DIFFERENCE' && (
                <button
                  type="button"
                  onClick={handleSwapSources}
                  title={t('mixer.swapSources')}
                  aria-label={t('mixer.swapSources')}
                  className="inline-flex items-center gap-1 rounded border border-[#00E5FF]/45 bg-[#061326] px-2 py-0.5 text-[10px] font-bold text-[#00E5FF] transition hover:bg-[#00E5FF]/15"
                >
                  <ArrowLeftRight className="h-3 w-3" aria-hidden="true" />
                  <span>A ↔ B</span>
                </button>
              )}
            </div>
            <div className="relative">
              <select
                aria-label={t('mixer.sourceBLabel')}
                value={sourceB}
                onChange={(e) => {
                  setSourceB(e.target.value);
                  setPreview(null);
                  setExcludedIds(new Set());
                }}
                className="w-full appearance-none rounded border border-[#FF1E8A]/45 bg-[#090118] py-1.5 pl-2.5 pr-8 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
              >
                {renderSourceOptions(isLiveTarget)}
              </select>
              <ChevronDown
                className="pointer-events-none absolute right-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-pink-300"
                aria-hidden="true"
              />
            </div>
          </div>
        ) : (
          mode === 'FILTER_SLICE' && (
            <div className="flex flex-col justify-end">
              <div className="flex flex-wrap items-center gap-2 rounded border border-[#00E5FF]/35 bg-[#061326]/75 px-2.5 py-1.5">
                <Filter className="h-3.5 w-3.5 shrink-0 text-[#00E5FF]" aria-hidden="true" />
                <span className="flex-1 text-[11px] text-cyan-100">
                  {activeFilterCount > 0
                    ? t('mixer.activeFiltersCount', { count: activeFilterCount })
                    : t('mixer.noActiveFilters')}
                </span>
                {filter && onFilterChange && (
                  <button
                    type="button"
                    onClick={() => setFiltersModalOpen(true)}
                    className="inline-flex items-center gap-1 rounded border border-[#00E5FF]/60 bg-[#090118] px-2 py-0.5 text-[11px] font-bold text-[#00E5FF] transition hover:bg-[#00E5FF]/15"
                  >
                    <SlidersHorizontal className="h-3 w-3" aria-hidden="true" />
                    <span>{t('mixer.editFilters')}</span>
                  </button>
                )}
              </div>
            </div>
          )
        )}
      </div>

      {isLiveTarget && mode !== 'DIFFERENCE' && (
        <div className="space-y-2">
          {extraLiveSources.map((srcId, idx) => (
            <div key={`extra-live-${idx}`} className="flex items-end gap-2">
              <div className="flex-1">
                <label className="mb-1 block text-[11px] font-bold uppercase tracking-wider text-pink-200">
                  {t('mixer.sourceNLabel', { index: idx + 3 })}
                </label>
                <div className="relative">
                  <select
                    aria-label={t('mixer.sourceNLabel', { index: idx + 3 })}
                    value={srcId}
                    onChange={(e) => {
                      const next = [...extraLiveSources];
                      next[idx] = e.target.value;
                      setExtraLiveSources(next);
                    }}
                    className="w-full appearance-none rounded border border-[#FF1E8A]/45 bg-[#090118] py-1.5 pl-2.5 pr-8 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
                  >
                    {renderSourceOptions(true)}
                  </select>
                  <ChevronDown
                    className="pointer-events-none absolute right-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-pink-300"
                    aria-hidden="true"
                  />
                </div>
              </div>
              <button
                type="button"
                aria-label={t('mixer.removeSource')}
                onClick={() =>
                  setExtraLiveSources((prev) => prev.filter((_, itemIndex) => itemIndex !== idx))
                }
                className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded border border-[#FF2E54]/45 text-[#FF2E54] transition hover:bg-[#FF2E54] hover:text-white"
              >
                <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            </div>
          ))}
          {liveSourceList.length < maxLiveSources && (
            <button
              type="button"
              onClick={() => setExtraLiveSources((prev) => [...prev, ''])}
              className="inline-flex items-center gap-1 rounded border border-[#00E5FF]/50 bg-[#061326] px-2.5 py-1 text-[11px] font-bold text-[#00E5FF] transition hover:bg-[#00E5FF]/15"
            >
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('mixer.addSource')}</span>
            </button>
          )}
        </div>
      )}

      <div className="rounded border border-[#FF1E8A]/35 bg-[#090118]/75 p-2.5 space-y-2">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span className="text-[11px] font-bold uppercase tracking-wider text-pink-200">
            {t('mixer.targetLabel')}
          </span>
          <div className="flex flex-wrap gap-1.5">
            <button
              type="button"
              onClick={() => {
                setTargetKind('new');
                setPreview(null);
              }}
              className={`rounded border px-2.5 py-1 text-[11px] font-bold transition ${
                targetKind === 'new'
                  ? 'border-[#FF2A85] bg-[#FF1E8A]/25 text-white'
                  : 'border-pink-500/35 text-pink-200/80 hover:text-white'
              }`}
            >
              {t('mixer.targetNew')}
            </button>
            <button
              type="button"
              onClick={() => {
                setTargetKind('existing');
                setPreview(null);
              }}
              className={`rounded border px-2.5 py-1 text-[11px] font-bold transition ${
                targetKind === 'existing'
                  ? 'border-[#FF2A85] bg-[#FF1E8A]/25 text-white'
                  : 'border-pink-500/35 text-pink-200/80 hover:text-white'
              }`}
            >
              {t('mixer.targetExisting')}
            </button>
            {supportsLiveTarget && (
              <button
                type="button"
                onClick={() => {
                  setTargetKind('live');
                  setPreview(null);
                  if (mineLists.some((w) => w.id === sourceA && w.liveLinked)) {
                    setSourceA(staticMineLists[0]?.id ?? '');
                  }
                  if (mineLists.some((w) => w.id === sourceB && w.liveLinked)) {
                    setSourceB(staticMineLists.find((w) => w.id !== sourceA)?.id ?? '');
                  }
                }}
                className={`inline-flex items-center gap-1 rounded border px-2.5 py-1 text-[11px] font-bold transition ${
                  isLiveTarget
                    ? 'border-[#00E5FF] bg-[#00E5FF]/20 text-[#00E5FF]'
                    : 'border-[#00E5FF]/40 text-cyan-200/80 hover:border-[#00E5FF] hover:text-[#00E5FF]'
                }`}
              >
                <Link2 className="h-3 w-3" aria-hidden="true" />
                <span>{t('mixer.targetLive')}</span>
              </button>
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {targetKind === 'new' || isLiveTarget ? (
            <input
              type="text"
              value={newWatchlistName}
              maxLength={100}
              onChange={(e) => setNewWatchlistName(e.target.value)}
              placeholder={t('mixer.newListPlaceholder')}
              aria-label={t('mixer.newListPlaceholder')}
              className="min-w-[200px] flex-1 rounded border border-[#FF1E8A]/45 bg-[#090118] px-2.5 py-1.5 text-xs text-white placeholder-pink-300/45 focus:border-[#00E5FF] focus:outline-none"
            />
          ) : allEditableTargets.length === 0 ? (
            <p className="flex-1 text-[11px] text-pink-200/75">{t('mixer.noOwnedTargets')}</p>
          ) : (
            <div className="relative min-w-[200px] flex-1">
              <select
                aria-label={t('mixer.selectTarget')}
                value={targetWatchlistId}
                onChange={(e) => {
                  setTargetWatchlistId(e.target.value);
                  setPreview(null);
                }}
                className="w-full appearance-none rounded border border-[#FF1E8A]/45 bg-[#090118] py-1.5 pl-2.5 pr-8 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
              >
                <option value="">{t('mixer.selectTarget')}</option>
                {editableSharedTargets.length > 0 ? (
                  <>
                    {staticMineLists.length > 0 && (
                      <optgroup label={t('mixer.groupMineTargets')}>
                        {staticMineLists.map((list) => (
                          <option key={list.id} value={list.id}>
                            {list.name} ({formatNumber(list.itemCount)})
                          </option>
                        ))}
                      </optgroup>
                    )}
                    <optgroup label={t('mixer.groupCollaborativeTargets')}>
                      {editableSharedTargets.map((list) => (
                        <option key={list.id} value={list.id}>
                          {list.name} ({t('library.byOwnerInline', { owner: list.ownerName })}) ({formatNumber(list.itemCount)})
                        </option>
                      ))}
                    </optgroup>
                  </>
                ) : (
                  staticMineLists.map((list) => (
                    <option key={list.id} value={list.id}>
                      {list.name} ({formatNumber(list.itemCount)})
                    </option>
                  ))
                )}
              </select>
              <ChevronDown
                className="pointer-events-none absolute right-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-pink-300"
                aria-hidden="true"
              />
            </div>
          )}

          {isLiveTarget ? (
            <button
              type="button"
              disabled={!canCreateLive}
              onClick={() => void handleCreateLive()}
              className="inline-flex shrink-0 items-center gap-1.5 rounded border-2 border-[#00E5FF] bg-[#00E5FF] px-3.5 py-1.5 text-xs font-extrabold text-[#061326] transition hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-40"
            >
              <Link2 className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('mixer.liveCreateButton')}</span>
            </button>
          ) : (
            <button
              type="button"
              disabled={!sourceA || (requiresSecondSource && !sourceB) || previewLoading}
              onClick={() => void runPreview()}
              className="inline-flex shrink-0 items-center gap-1.5 rounded border-2 border-[#00E5FF]/80 bg-[#061326] px-3 py-1.5 text-xs font-bold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#061326] disabled:opacity-40"
            >
              <Layers className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('mixer.previewButton')}</span>
            </button>
          )}
        </div>

        {isLiveTarget && (
          <div className="space-y-1 text-[11px] text-cyan-200/85">
            <p>{t('mixer.liveDepthHint')}</p>
            {hasVirtualLiveSource && (
              <p className="text-amber-200/90">{t('mixer.liveVirtualPrivateHint')}</p>
            )}
          </div>
        )}
      </div>

      {error && (
        <p role="alert" className="rounded border border-[#FF2E54]/60 bg-[#FF2E54]/10 px-2.5 py-1.5 text-xs text-[#FF6B8A]">
          {error}
        </p>
      )}

      {!isLiveTarget && !preview && !previewLoading && (
        <div className="rounded border border-dashed border-[#FF1E8A]/30 bg-[#090118]/50 px-3 py-5 text-center text-xs text-purple-200/75">
          {t('mixer.noPreviewYet')}
        </div>
      )}

      {preview && (
        <div className="space-y-2 rounded border border-[#FF1E8A]/40 bg-[#090118]/75 p-2.5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                onClick={() => setPreviewTab('new')}
                className={`rounded border px-2 py-1 text-[11px] font-bold transition ${
                  previewTab === 'new'
                    ? 'border-[#39FF14] bg-[#39FF14]/15 text-[#39FF14]'
                    : 'border-purple-500/35 text-purple-200/80 hover:text-white'
                }`}
              >
                {t('mixer.showNewTab', { count: formatNumber(preview.newItemCount) })}
              </button>
              {targetKind === 'existing' && (
                <button
                  type="button"
                  onClick={() => setPreviewTab('duplicates')}
                  className={`rounded border px-2 py-1 text-[11px] font-bold transition ${
                    previewTab === 'duplicates'
                      ? 'border-[#FFE600] bg-[#FFE600]/15 text-[#FFE600]'
                      : 'border-purple-500/35 text-purple-200/80 hover:text-white'
                  }`}
                >
                  {t('mixer.showDuplicatesTab', { count: formatNumber(preview.duplicateCount) })}
                </button>
              )}
              <span className="font-mono text-[11px] text-purple-200/85">
                {t('mixer.selectedCount', {
                  selected: formatNumber(selectedNewCount),
                  total: formatNumber(preview.newItemCount),
                })}
              </span>
            </div>

            {previewTab === 'new' && filteredPreviewItems.length > 0 && (
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={selectAllVisible}
                  className="rounded border border-purple-500/40 px-2 py-0.5 text-[11px] font-semibold text-purple-200 hover:border-[#39FF14] hover:text-[#39FF14]"
                >
                  {t('mixer.selectAll')}
                </button>
                <button
                  type="button"
                  onClick={deselectAllVisible}
                  className="rounded border border-purple-500/40 px-2 py-0.5 text-[11px] font-semibold text-purple-200 hover:border-[#FF2E54] hover:text-[#FF2E54]"
                >
                  {t('mixer.deselectAll')}
                </button>
              </div>
            )}
          </div>

          {preview.truncated && (
            <p className="text-[11px] text-[#FFE600]">{t('mixer.truncatedNotice')}</p>
          )}

          <div className="relative">
            <Search
              className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-[#00E5FF]"
              aria-hidden="true"
            />
            <input
              type="text"
              value={previewFilter}
              onChange={(e) => setPreviewFilter(e.target.value)}
              placeholder={t('mixer.filterPreviewPlaceholder')}
              aria-label={t('mixer.filterPreviewPlaceholder')}
              className="w-full rounded border border-purple-500/40 bg-[#090118] py-1 pl-8 pr-7 text-xs text-white placeholder-purple-300/45 focus:border-[#00E5FF] focus:outline-none"
            />
            {previewFilter && (
              <button
                type="button"
                aria-label={t('common.dismiss')}
                onClick={() => setPreviewFilter('')}
                className="absolute right-2 top-1/2 -translate-y-1/2 text-purple-300 hover:text-white"
              >
                <X className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            )}
          </div>

          {filteredPreviewItems.length === 0 ? (
            <p className="py-4 text-center text-xs text-purple-200/75">
              {previewTab === 'new' ? t('mixer.noNewTitles') : t('mixer.noDuplicateTitles')}
            </p>
          ) : (
            <div className="relative">
              <div
                ref={scrollParentRef}
                onScroll={scheduleScrollCueUpdate}
                className="scrollbar-none h-56 overflow-y-auto pr-0.5"
              >
                <div
                  style={{
                    height: `${rowVirtualizer.getTotalSize()}px`,
                    width: '100%',
                    position: 'relative',
                  }}
                >
                  {rowVirtualizer.getVirtualItems().map((virtualRow) => {
                    const rowItem = filteredPreviewItems[virtualRow.index];
                    if (!rowItem) return null;
                    const selectable = previewTab === 'new';
                    const checked = selectable && !excludedIds.has(rowItem.id);
                    return (
                      <div
                        key={rowItem.id}
                        style={{
                          position: 'absolute',
                          top: 0,
                          left: 0,
                          width: '100%',
                          height: `${virtualRow.size - 4}px`,
                          transform: `translateY(${virtualRow.start}px)`,
                        }}
                      >
                        <MixerPreviewRow
                          item={rowItem}
                          selectable={selectable}
                          checked={checked}
                          onToggle={toggleExcluded}
                        />
                      </div>
                    );
                  })}
                </div>
              </div>

              <ScrollCue
                visible={showScrollCue}
                fadeClassName="pointer-events-none absolute inset-x-0 bottom-0 flex h-8 items-end justify-center bg-gradient-to-t from-[#090118] via-[#090118]/75 to-transparent pb-1"
                iconClassName="h-3.5 w-3.5 animate-bounce text-[#00E5FF]"
              />
            </div>
          )}

          <div className="flex justify-end pt-1">
            <button
              type="button"
              disabled={!canApply}
              onClick={() => void handleApply()}
              className="inline-flex items-center gap-1.5 rounded border-2 border-[#39FF14] bg-[#39FF14] px-4 py-1.5 text-xs font-extrabold text-[#090118] transition hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-40"
            >
              <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
              <span>
                {targetKind === 'new'
                  ? t('mixer.applyCreateButton', { count: formatNumber(selectedNewCount) })
                  : t('mixer.applyAddButton', { count: formatNumber(selectedNewCount) })}
              </span>
            </button>
          </div>
        </div>
      )}

      {filtersModalOpen && filter && onFilterChange && (
        <FilterCriteriaModal
          titleId="mixer-filters-modal-title"
          title={t('mixer.filtersModalTitle')}
          metadata={filterMetadata}
          filter={filter}
          flavor={queryFlavor}
          isGuest={false}
          effectiveWatchRegion={effectiveWatchRegion}
          subscriptionCount={subscriptionCount}
          availableWatchlists={availableWatchlists}
          maxWidthClass="max-w-2xl"
          showReset={Boolean(onFilterReset)}
          onOpenWatchSettings={onOpenWatchSettings}
          onChange={onFilterChange}
          onReset={onFilterReset}
          onClose={() => setFiltersModalOpen(false)}
          onDone={() => void runPreview()}
        />
      )}
    </div>
  );
}
