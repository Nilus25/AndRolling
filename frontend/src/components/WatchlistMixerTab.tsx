import { memo, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useVirtualizer } from '@tanstack/react-virtual';
import {
  ArrowLeftRight,
  Check,
  ChevronDown,
  Filter,
  Layers,
  Search,
  SlidersHorizontal,
  Sparkles,
  Star,
  X,
} from 'lucide-react';
import { api, toFilterCriteriaRequest, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import type {
  FilterMetadata,
  FilterState,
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
import { VIRTUAL_OVERSCAN } from '../utils/constants';
import { getErrorMessage, isAbortError } from '../utils/errors';
import { countActiveFilters, FilterControls } from './FilterPanel';
import { Modal } from './ui/Modal';

export interface WatchlistMixerPreset {
  mode: WatchlistOperationMode;
  sourceAId: string | null;
  autoPreview?: boolean;
}

interface WatchlistMixerTabProps {
  mineLists: WatchlistResponse[];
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
  onFilterChange?: (next: FilterState) => void;
  onFilterReset?: () => void;
  onOpenWatchSettings?: () => void;
  onFiltersModalOpenChange?: (open: boolean) => void;
  onApplyOperation: (req: WatchlistOperationRequest) => Promise<WatchlistOperationApplyResponse | null>;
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
  onFilterChange,
  onFilterReset,
  onOpenWatchSettings,
  onFiltersModalOpenChange,
  onApplyOperation,
  onAppliedClose,
  apiClient = api,
}: WatchlistMixerTabProps) {
  const { t, translateMediaType, translateWatchlistName, formatNumber } = useI18n();

  const defaultSourceA =
    preset?.sourceAId ??
    selectedWatchlistId ??
    mineLists[0]?.id ??
    officialLists[0]?.id ??
    virtualLists[0]?.id ??
    '';
  const defaultSourceB =
    mineLists.find((w) => w.id !== defaultSourceA)?.id ??
    officialLists.find((w) => w.id !== defaultSourceA)?.id ??
    subscribedLists.find((w) => w.id !== defaultSourceA)?.id ??
    virtualLists.find((v) => v.id !== defaultSourceA)?.id ??
    '';

  const [mode, setMode] = useState<WatchlistOperationMode>(preset?.mode ?? 'COPY');
  const [sourceA, setSourceA] = useState<string>(defaultSourceA);
  const [sourceB, setSourceB] = useState<string>(defaultSourceB);
  const [targetKind, setTargetKind] = useState<'new' | 'existing'>('new');
  const [newWatchlistName, setNewWatchlistName] = useState<string>('');
  const [targetWatchlistId, setTargetWatchlistId] = useState<string>(mineLists[0]?.id ?? '');

  const [preview, setPreview] = useState<WatchlistOperationPreviewResponse | null>(null);
  const [previewTab, setPreviewTab] = useState<'new' | 'duplicates'>('new');
  const [previewFilter, setPreviewFilter] = useState<string>('');
  const [excludedIds, setExcludedIds] = useState<Set<string>>(() => new Set());
  const [previewLoading, setPreviewLoading] = useState<boolean>(false);
  const [applying, setApplying] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [filtersModalOpen, setFiltersModalOpen] = useState<boolean>(false);
  const [atBottom, setAtBottom] = useState<boolean>(false);

  const previewAbortRef = useRef<AbortController | null>(null);
  const scrollParentRef = useRef<HTMLDivElement | null>(null);
  const scrollCueRafRef = useRef<number | null>(null);
  const autoPreviewRanRef = useRef<boolean>(false);

  const requiresSecondSource =
    mode === 'UNION' || mode === 'INTERSECTION' || mode === 'DIFFERENCE';

  useEffect(() => {
    onFiltersModalOpenChange?.(filtersModalOpen);
  }, [filtersModalOpen, onFiltersModalOpenChange]);

  useEffect(() => {
    return () => {
      previewAbortRef.current?.abort();
      onFiltersModalOpenChange?.(false);
      if (scrollCueRafRef.current !== null) {
        cancelAnimationFrame(scrollCueRafRef.current);
      }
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
    if (targetKind === 'existing' && !targetWatchlistId && mineLists.length > 0) {
      setTargetWatchlistId(mineLists[0].id);
    }
  }, [mineLists, targetKind, targetWatchlistId]);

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

  const rowVirtualizer = useVirtualizer({
    count: filteredPreviewItems.length,
    getScrollElement: () => scrollParentRef.current,
    estimateSize: () => MIXER_ROW_ESTIMATE_PX,
    overscan: VIRTUAL_OVERSCAN,
    observeElementRect,
  });

  const updateScrollCue = useCallback(() => {
    const el = scrollParentRef.current;
    if (!el) return;
    const isScrollable = el.scrollHeight - el.clientHeight > 6;
    const reachedBottom = !isScrollable || el.scrollHeight - el.scrollTop - el.clientHeight <= 8;
    setAtBottom(reachedBottom);
  }, []);

  useEffect(() => {
    updateScrollCue();
  }, [filteredPreviewItems.length, previewTab, updateScrollCue]);

  const handleScroll = useCallback(() => {
    if (scrollCueRafRef.current !== null) return;
    scrollCueRafRef.current = requestAnimationFrame(() => {
      scrollCueRafRef.current = null;
      updateScrollCue();
    });
  }, [updateScrollCue]);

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

  const renderSourceOptions = () => (
    <>
      <option value="">{t('mixer.selectSource')}</option>
      {mineLists.length > 0 && (
        <optgroup label={t('mixer.groupMine')}>
          {mineLists.map((list) => (
            <option key={list.id} value={list.id}>
              {list.name} ({formatNumber(list.itemCount)})
            </option>
          ))}
        </optgroup>
      )}
      {subscribedLists.length > 0 && (
        <optgroup label={t('mixer.groupFollowed')}>
          {subscribedLists.map((list) => (
            <option key={list.id} value={list.id}>
              {list.name} ({formatNumber(list.itemCount)})
            </option>
          ))}
        </optgroup>
      )}
      {officialLists.length > 0 && (
        <optgroup label={t('mixer.groupOfficial')}>
          {officialLists.map((list) => (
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
              {renderSourceOptions()}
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
                {renderSourceOptions()}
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

      <div className="rounded border border-[#FF1E8A]/35 bg-[#090118]/75 p-2.5 space-y-2">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span className="text-[11px] font-bold uppercase tracking-wider text-pink-200">
            {t('mixer.targetLabel')}
          </span>
          <div className="flex gap-1.5">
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
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {targetKind === 'new' ? (
            <input
              type="text"
              value={newWatchlistName}
              maxLength={100}
              onChange={(e) => setNewWatchlistName(e.target.value)}
              placeholder={t('mixer.newListPlaceholder')}
              aria-label={t('mixer.newListPlaceholder')}
              className="min-w-[200px] flex-1 rounded border border-[#FF1E8A]/45 bg-[#090118] px-2.5 py-1.5 text-xs text-white placeholder-pink-300/45 focus:border-[#00E5FF] focus:outline-none"
            />
          ) : mineLists.length === 0 ? (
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
                {mineLists.map((list) => (
                  <option key={list.id} value={list.id}>
                    {list.name} ({formatNumber(list.itemCount)})
                  </option>
                ))}
              </select>
              <ChevronDown
                className="pointer-events-none absolute right-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-pink-300"
                aria-hidden="true"
              />
            </div>
          )}

          <button
            type="button"
            disabled={!sourceA || (requiresSecondSource && !sourceB) || previewLoading}
            onClick={() => void runPreview()}
            className="inline-flex shrink-0 items-center gap-1.5 rounded border-2 border-[#00E5FF]/80 bg-[#061326] px-3 py-1.5 text-xs font-bold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#061326] disabled:opacity-40"
          >
            <Layers className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t('mixer.previewButton')}</span>
          </button>
        </div>
      </div>

      {error && (
        <p role="alert" className="rounded border border-[#FF2E54]/60 bg-[#FF2E54]/10 px-2.5 py-1.5 text-xs text-[#FF6B8A]">
          {error}
        </p>
      )}

      {!preview && !previewLoading && (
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
                onScroll={handleScroll}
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

              {showScrollCue && (
                <>
                  <div
                    aria-hidden="true"
                    className="pointer-events-none absolute inset-x-0 bottom-0 h-8 bg-gradient-to-t from-[#090118] via-[#090118]/75 to-transparent"
                  />
                  <div className="pointer-events-none absolute bottom-1 left-1/2 -translate-x-1/2">
                    <ChevronDown className="h-3.5 w-3.5 animate-bounce text-[#00E5FF]" aria-hidden="true" />
                  </div>
                </>
              )}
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
        <Modal
          titleId="mixer-filters-modal-title"
          onClose={() => setFiltersModalOpen(false)}
          wrapperClassName="w-full max-w-2xl"
          panelClassName="neo-panel-purple flex max-h-[85dvh] w-full flex-col overflow-hidden text-white"
        >
          <div className="flex items-center justify-between gap-2 border-b border-purple-500/30 px-4 py-3">
            <div className="flex items-center gap-2">
              <SlidersHorizontal className="h-4 w-4 text-[#D946EF]" aria-hidden="true" />
              <h3 id="mixer-filters-modal-title" className="text-sm font-extrabold text-white">
                {t('mixer.filtersModalTitle')}
              </h3>
            </div>
            <div className="flex items-center gap-2">
              {onFilterReset && (
                <button
                  type="button"
                  onClick={onFilterReset}
                  className="rounded border border-[#FF2E54]/60 px-2.5 py-1 text-xs font-bold text-[#FF6B8A] hover:bg-[#FF2E54] hover:text-white"
                >
                  {t('filter.reset')}
                </button>
              )}
              <button
                type="button"
                onClick={() => setFiltersModalOpen(false)}
                aria-label={t('common.close')}
                className="rounded border border-purple-400/30 p-1 text-purple-200 hover:border-[#FF2E54] hover:text-[#FF2E54]"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          </div>

          <div className="scrollbar-none min-h-0 flex-1 overflow-y-auto p-4">
            <FilterControls
              metadata={filterMetadata}
              filter={filter}
              flavor={queryFlavor}
              isGuest={false}
              effectiveWatchRegion={effectiveWatchRegion}
              subscriptionCount={subscriptionCount}
              onOpenWatchSettings={onOpenWatchSettings}
              onChange={onFilterChange}
            />
          </div>

          <div className="flex justify-end border-t border-purple-500/30 bg-[#090118]/75 px-4 py-2.5">
            <button
              type="button"
              onClick={() => {
                setFiltersModalOpen(false);
                void runPreview();
              }}
              className="rounded border-2 border-[#39FF14] bg-[#39FF14]/15 px-4 py-1.5 text-xs font-extrabold text-[#39FF14] hover:bg-[#39FF14] hover:text-[#090118]"
            >
              {t('common.done')}
            </button>
          </div>
        </Modal>
      )}
    </div>
  );
}
