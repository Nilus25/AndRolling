import { memo, useEffect, useMemo, useRef, useState } from 'react';
import { ArrowDown, ArrowUp, Check, ChevronDown } from 'lucide-react';
import { useI18n } from '../../i18n';
import type { SortBy, SortDirection } from '../../types/api';
import { WATCHLIST_SORT_OPTIONS } from '../../utils/sortOptions';

interface SortDropdownProps {
  sortBy: SortBy;
  sortDir: SortDirection;
  isGuest?: boolean;
  onChangeSort: (nextSortBy: SortBy, nextSortDir: SortDirection) => void;
  showDirectionToggle?: boolean;
  showActiveLabel?: boolean;
  menuAlign?: 'left' | 'right';
}

export const SortDropdown = memo(function SortDropdown({
  sortBy,
  sortDir,
  isGuest = false,
  onChangeSort,
  showDirectionToggle = false,
  showActiveLabel = false,
  menuAlign = 'right',
}: SortDropdownProps) {
  const { t } = useI18n();
  const [sortMenuOpen, setSortMenuOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement | null>(null);
  const optionRefs = useRef<(HTMLButtonElement | null)[]>([]);

  const sortOptions = useMemo(
    () => (isGuest ? WATCHLIST_SORT_OPTIONS.filter((opt) => !opt.authOnly) : WATCHLIST_SORT_OPTIONS),
    [isGuest],
  );
  const activeSortOption = sortOptions.find((o) => o.value === sortBy);
  const activeSortLabel = activeSortOption ? t(activeSortOption.labelKey) : t('browser.sortDefault');

  useEffect(() => {
    if (!sortMenuOpen) return;
    const handleOutside = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setSortMenuOpen(false);
      }
    };
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setSortMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    document.addEventListener('keydown', handleKey);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('keydown', handleKey);
    };
  }, [sortMenuOpen]);

  return (
    <div ref={menuRef} className={`relative flex items-center gap-1 ${showActiveLabel ? 'shrink-0' : ''}`}>
      {showDirectionToggle && sortBy !== 'DEFAULT' && (
        <button
          type="button"
          aria-label={
            sortDir === 'ASC' ? 'Sort ascending, switch to descending' : 'Sort descending, switch to ascending'
          }
          title={sortDir === 'ASC' ? 'Ascending (click to flip)' : 'Descending (click to flip)'}
          onClick={() => onChangeSort(sortBy, sortDir === 'ASC' ? 'DESC' : 'ASC')}
          className="inline-flex items-center justify-center rounded border border-[#FF7A00]/60 bg-[#090118] p-1 text-[#FFE600] transition hover:border-[#39FF14] hover:text-[#39FF14]"
        >
          {sortDir === 'ASC' ? (
            <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
          ) : (
            <ArrowDown className="h-3.5 w-3.5" aria-hidden="true" />
          )}
        </button>
      )}

      <button
        type="button"
        aria-haspopup="listbox"
        aria-expanded={sortMenuOpen}
        aria-label={showActiveLabel ? `${t('browser.sortLabel')}: ${activeSortLabel}` : undefined}
        title={showActiveLabel ? undefined : `Sort: ${activeSortLabel}`}
        onClick={() => setSortMenuOpen((v) => !v)}
        className={
          showActiveLabel
            ? 'inline-flex items-center gap-1.5 rounded border border-[#FF7A00]/60 bg-[#14062B] px-3 py-1.5 text-xs font-bold text-[#FF9E44] transition hover:border-[#FF7A00] hover:text-white'
            : `inline-flex min-h-[34px] shrink-0 items-center gap-1 whitespace-nowrap rounded border px-2.5 py-1.5 text-[11px] font-bold transition sm:min-h-0 sm:px-2 sm:py-1 ${
                sortBy !== 'DEFAULT'
                  ? 'border-[#FFE600]/70 bg-[#FF7A00]/20 text-[#FFE600]'
                  : 'border-[#FF7A00]/45 bg-[#090118] text-orange-200/85 hover:border-[#FF9E44] hover:text-[#FF9E44]'
              }`
        }
      >
        <span>{showActiveLabel ? `${t('browser.sortLabel')}: ${activeSortLabel}` : t('browser.sortLabel')}</span>
        <ChevronDown className={showActiveLabel ? 'h-3.5 w-3.5 shrink-0' : 'h-3 w-3 shrink-0'} aria-hidden="true" />
      </button>

      {sortMenuOpen && (
        <div
          role="listbox"
          aria-label="Sort watchlist items"
          className={`absolute top-full z-20 mt-1.5 rounded border-2 border-[#FF7A00] bg-[#090118] p-1 shadow-[0_8px_24px_rgba(0,0,0,0.75)] ${
            menuAlign === 'left' ? 'left-0 w-48' : 'right-0 w-44'
          }`}
        >
          {sortOptions.map((opt, idx) => {
            const selected = sortBy === opt.value;
            return (
              <button
                key={opt.value}
                ref={(el) => {
                  optionRefs.current[idx] = el;
                }}
                type="button"
                role="option"
                aria-selected={selected}
                onKeyDown={(e) => {
                  if (e.key === 'ArrowDown') {
                    e.preventDefault();
                    optionRefs.current[(idx + 1) % sortOptions.length]?.focus();
                  } else if (e.key === 'ArrowUp') {
                    e.preventDefault();
                    optionRefs.current[(idx - 1 + sortOptions.length) % sortOptions.length]?.focus();
                  }
                }}
                onClick={() => {
                  onChangeSort(opt.value, opt.defaultDir);
                  setSortMenuOpen(false);
                }}
                className={`flex w-full items-center justify-between rounded px-2.5 py-1.5 text-left text-xs font-bold transition ${
                  selected
                    ? 'bg-[#FF7A00] text-[#090118]'
                    : 'text-orange-100 hover:bg-[#1E0B3B] hover:text-[#39FF14]'
                }`}
              >
                <span>{t(opt.labelKey)}</span>
                {selected && <Check className="h-3.5 w-3.5" aria-hidden="true" />}
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
});
