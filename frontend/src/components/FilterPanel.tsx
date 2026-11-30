import { useMemo, useState } from 'react';
import { ChevronDown, ChevronUp, EyeOff, RotateCcw, Search, SlidersHorizontal } from 'lucide-react';
import type { FilterMetadata, FilterState, QueryFlavor } from '../types/api';
import { MIN_RELEASE_YEAR } from '../utils/constants';
import {
  formatOperatorLabel,
  getActiveTermsFromQuery,
  normalizeKey,
  toggleTermInQuery,
} from '../utils/query';
import { QueryConstructor } from './QueryConstructor';

interface FilterPanelProps {
  metadata: FilterMetadata | null;
  filter: FilterState;
  flavor: QueryFlavor;
  onChange: (next: FilterState) => void;
  onReset: () => void;
}

export function FilterPanel({ metadata, filter, flavor, onChange, onReset }: FilterPanelProps) {
  const [open, setOpen] = useState(false);

  const activeQueryTerms = useMemo(
    () => getActiveTermsFromQuery(filter.query, metadata),
    [filter.query, metadata],
  );

  const activeCount =
    (filter.minRating ? 1 : 0) +
    (filter.maxRating ? 1 : 0) +
    (filter.minYear ? 1 : 0) +
    (filter.maxYear ? 1 : 0) +
    (filter.minRuntime ? 1 : 0) +
    (filter.maxRuntime ? 1 : 0) +
    (filter.minVotes ? 1 : 0) +
    (filter.maxVotes ? 1 : 0) +
    (filter.keywords.trim() ? 1 : 0) +
    (filter.query.trim() ? 1 : 0) +
    filter.genres.length +
    filter.mediaTypes.length;

  const hasAnyFilter = activeCount > 0 || filter.excludeSeen;

  const handleToggleChip = (label: string, kind: 'genre' | 'mediaType') => {
    const nextQuery = toggleTermInQuery(filter.query, label, kind, metadata);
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
    <div>
      <div className="relative overflow-hidden flex flex-wrap items-center justify-between gap-2 border-b-2 border-[#D946EF]/35 bg-[#0D031F]/85 px-5 py-3">
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 overflow-hidden [mask-image:linear-gradient(to_right,transparent_0%,transparent_34%,black_58%,black_100%)]"
        >
          <div className="flex h-full gap-9 pl-6 origin-top -skew-x-[26deg]">
            {Array.from({ length: 14 }, (_, idx) => (
              <div key={idx} className="h-full w-7 shrink-0 bg-[#D946EF]/[0.13]" />
            ))}
          </div>
        </div>

        <div className="relative z-10 flex items-center gap-2">
          <button
            type="button"
            aria-expanded={open}
            onClick={() => setOpen((v) => !v)}
            className="inline-flex items-center gap-2 rounded border-2 border-purple-400 bg-[#090118] px-3.5 py-1.5 text-xs font-bold text-purple-200 transition hover:border-[#39FF14] hover:text-[#39FF14]"
          >
            <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Filters</span>
            {activeCount > 0 && (
              <span className="rounded bg-[#39FF14] px-1.5 text-[11px] font-extrabold text-[#090118]">
                {activeCount}
              </span>
            )}
            {open ? (
              <ChevronUp className="h-3.5 w-3.5" aria-hidden="true" />
            ) : (
              <ChevronDown className="h-3.5 w-3.5" aria-hidden="true" />
            )}
          </button>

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
            <span>{filter.excludeSeen ? 'Unseen Only' : 'Include Seen'}</span>
          </button>
        </div>

        {hasAnyFilter && (
          <button
            type="button"
            onClick={onReset}
            className="relative z-10 inline-flex items-center gap-1 rounded border-2 border-[#FF2E54]/60 bg-[#FF2E54]/10 px-2.5 py-1.5 text-xs font-bold text-[#FF6B8A] hover:bg-[#FF2E54] hover:text-white"
          >
            <RotateCcw className="h-3 w-3" aria-hidden="true" />
            <span>Reset Filters</span>
          </button>
        )}
      </div>

      {open && (
        <div className="px-5 pt-5">
          <div className="animate-pop-card space-y-4 rounded border-2 border-purple-500/70 bg-[#090118] p-4">
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
            <input
              type="number"
              aria-label="Minimum IMDb rating"
              step="0.1"
              min="0"
              max="10"
              placeholder="Min Rating"
              value={filter.minRating}
              onChange={(e) => onChange({ ...filter, minRating: e.target.value })}
              className="rounded border-2 border-[#FFE600]/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-[#FFE600] placeholder-purple-300/40 focus:border-[#FFE600] focus:outline-none"
            />
            <input
              type="number"
              aria-label="Maximum IMDb rating"
              step="0.1"
              min="0"
              max="10"
              placeholder="Max Rating"
              value={filter.maxRating}
              onChange={(e) => onChange({ ...filter, maxRating: e.target.value })}
              className="rounded border-2 border-[#FFE600]/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-[#FFE600] placeholder-purple-300/40 focus:border-[#FFE600] focus:outline-none"
            />
            <input
              type="number"
              aria-label="Minimum release year"
              min={metadata?.minYear ?? MIN_RELEASE_YEAR}
              placeholder="Min Year"
              value={filter.minYear}
              onChange={(e) => onChange({ ...filter, minYear: e.target.value })}
              className="rounded border-2 border-purple-500/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-purple-400 focus:outline-none"
            />
            <input
              type="number"
              aria-label="Maximum release year"
              min={metadata?.minYear ?? MIN_RELEASE_YEAR}
              placeholder="Max Year"
              value={filter.maxYear}
              onChange={(e) => onChange({ ...filter, maxYear: e.target.value })}
              className="rounded border-2 border-purple-500/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-purple-400 focus:outline-none"
            />
            <input
              type="number"
              aria-label="Minimum runtime in minutes"
              min="0"
              step="5"
              placeholder="Min Runtime (m)"
              value={filter.minRuntime}
              onChange={(e) => onChange({ ...filter, minRuntime: e.target.value })}
              className="rounded border-2 border-[#00E5FF]/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-[#00E5FF] placeholder-purple-300/40 focus:border-[#00E5FF] focus:outline-none"
            />
            <input
              type="number"
              aria-label="Maximum runtime in minutes"
              min="0"
              step="5"
              placeholder="Max Runtime (m)"
              value={filter.maxRuntime}
              onChange={(e) => onChange({ ...filter, maxRuntime: e.target.value })}
              className="rounded border-2 border-[#00E5FF]/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-[#00E5FF] placeholder-purple-300/40 focus:border-[#00E5FF] focus:outline-none"
            />
            <input
              type="number"
              aria-label="Minimum vote count"
              min="0"
              step="1000"
              placeholder="Min Votes"
              value={filter.minVotes}
              onChange={(e) => onChange({ ...filter, minVotes: e.target.value })}
              className="rounded border-2 border-purple-500/45 bg-[#14062B] px-3 py-2 text-xs font-semibold text-purple-100 placeholder-purple-300/40 focus:border-purple-400 focus:outline-none"
            />
            <input
              type="number"
              aria-label="Maximum vote count"
              min="0"
              step="1000"
              placeholder="Max Votes"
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
              placeholder="Keywords (title, original title, or director, comma-separated)..."
              value={filter.keywords}
              onChange={(e) => onChange({ ...filter, keywords: e.target.value })}
              className="w-full rounded border-2 border-purple-500/50 bg-[#14062B] pl-9 pr-3 py-2 text-xs font-semibold text-[#39FF14] placeholder-purple-300/40 focus:border-[#39FF14] focus:outline-none"
            />
          </div>

          {metadata && (
            <>
              <div className="space-y-1.5">
                <div className="flex items-center justify-between">
                  <p className="font-display text-xs font-bold text-[#39FF14]">Genres</p>
                  <span className="text-[10px] font-semibold text-purple-300/55">
                    Click to toggle into Query ({formatOperatorLabel('OR', flavor)})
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
                        {g}
                      </button>
                    );
                  })}
                </div>
              </div>

              <div className="space-y-1.5">
                <p className="font-display text-xs font-bold text-[#FF5CA8]">Media Types</p>
                <div className="flex flex-wrap gap-1.5">
                  {metadata.mediaTypes.map((t) => {
                    const active = filter.mediaTypes.includes(t) || activeQueryTerms.has(normalizeKey(t));
                    return (
                      <button
                        key={t}
                        type="button"
                        aria-pressed={active}
                        onClick={() => handleToggleChip(t, 'mediaType')}
                        className={`rounded-full px-3 py-1 text-xs font-extrabold transition ${
                          active
                            ? 'casino-chip-pink'
                            : 'border-2 border-purple-500/40 bg-[#14062B] text-purple-100 hover:border-[#FF1E8A]'
                        }`}
                      >
                        {t}
                      </button>
                    );
                  })}
                </div>
              </div>
            </>
          )}

          <QueryConstructor
            query={filter.query}
            metadata={metadata}
            flavor={flavor}
            onChange={(nextQuery) => onChange({ ...filter, query: nextQuery })}
          />
          </div>
        </div>
      )}
    </div>
  );
}
