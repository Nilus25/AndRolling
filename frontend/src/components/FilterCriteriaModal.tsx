import { memo } from 'react';
import { ArrowLeft, SlidersHorizontal, X } from 'lucide-react';
import { useI18n } from '../i18n';
import type { FilterMetadata, FilterState, QueryFlavor } from '../types/api';
import type { AutocompleteWatchlistOption } from '../utils/query';
import { FilterControls } from './FilterPanel';
import { Modal } from './ui/Modal';

interface FilterCriteriaModalProps {
  titleId: string;
  title: string;
  metadata: FilterMetadata | null;
  filter: FilterState;
  flavor: QueryFlavor;
  isGuest?: boolean;
  effectiveWatchRegion?: string;
  subscriptionCount?: number;
  availableWatchlists?: readonly AutocompleteWatchlistOption[];
  closeDisabled?: boolean;
  maxWidthClass?: string;
  showReset?: boolean;
  showMobileBackArrow?: boolean;
  onOpenWatchSettings?: () => void;
  onChange: (next: FilterState) => void;
  onReset?: () => void;
  onClose: () => void;
  onDone?: () => void;
}

export const FilterCriteriaModal = memo(function FilterCriteriaModal({
  titleId,
  title,
  metadata,
  filter,
  flavor,
  isGuest = false,
  effectiveWatchRegion,
  subscriptionCount,
  availableWatchlists,
  closeDisabled = false,
  maxWidthClass = 'max-w-3xl',
  showReset = true,
  showMobileBackArrow = false,
  onOpenWatchSettings,
  onChange,
  onReset,
  onClose,
  onDone,
}: FilterCriteriaModalProps) {
  const { t } = useI18n();

  return (
    <Modal
      titleId={titleId}
      onClose={onClose}
      closeDisabled={closeDisabled}
      panelClassName={`neo-panel-purple flex max-h-[85dvh] w-full ${maxWidthClass} flex-col border-[#D946EF]/70 !p-0 overflow-hidden text-white`}
      wrapperClassName={`w-full ${maxWidthClass}`}
    >
      <div className="flex items-center justify-between gap-3 border-b border-purple-500/35 px-3.5 py-3 sm:px-5">
        <div className="flex items-center gap-2.5">
          {showMobileBackArrow && (
            <button
              type="button"
              onClick={onClose}
              aria-label={t('common.back')}
              className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-purple-400/35 bg-[#090118]/90 text-purple-100 transition active:scale-95 hover:border-[#00E5FF] hover:text-[#00E5FF] sm:hidden"
            >
              <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            </button>
          )}
          <SlidersHorizontal
            className={showMobileBackArrow ? 'hidden h-4 w-4 text-[#D946EF] sm:block' : 'h-4 w-4 text-[#D946EF]'}
            aria-hidden="true"
          />
          <h3 id={titleId} className="text-base font-extrabold text-white">
            {title}
          </h3>
        </div>
        <div className="flex items-center gap-2">
          {showReset && onReset && (
            <button
              type="button"
              onClick={onReset}
              className="rounded border border-[#FF2E54]/60 bg-[#FF2E54]/10 px-2.5 py-1 text-xs font-bold text-[#FF6B8A] transition hover:bg-[#FF2E54] hover:text-white"
            >
              {t('filter.reset')}
            </button>
          )}
          <button
            type="button"
            onClick={onClose}
            aria-label={t('common.close')}
            className={`${
              showMobileBackArrow ? 'hidden sm:inline-flex ' : ''
            }rounded-md border border-purple-400/30 p-1.5 text-purple-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54]`}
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

      <div className="flex items-center justify-end border-t border-purple-500/30 bg-[#090118]/75 px-3.5 py-2.5 sm:px-5">
        <button
          type="button"
          onClick={() => {
            onClose();
            onDone?.();
          }}
          className="rounded border-2 border-[#39FF14] bg-[#39FF14]/15 px-4 py-1.5 text-xs font-extrabold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118]"
        >
          {t('common.done')}
        </button>
      </div>
    </Modal>
  );
});
