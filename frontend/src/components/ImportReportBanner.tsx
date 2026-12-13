import type { WatchlistImportReportResponse } from '../types/api';

interface ImportReportBannerProps {
  report: WatchlistImportReportResponse;
  onDismiss: () => void;
}

export function ImportReportBanner({ report, onDismiss }: ImportReportBannerProps) {
  return (
    <div className="flex items-start justify-between gap-3 rounded-md border-2 border-[#FF7A00] bg-[#240D02] px-4 py-3 text-xs text-orange-100 shadow-[4px_4px_0px_#FF7A00]">
      <div className="space-y-1">
        <p className="font-bold text-[#FFE600]">
          Import summary: {report.linkedCount} linked, {report.newlyCatalogedCount} newly cataloged
          {(report.seenApplied ?? 0) > 0 && `, ${report.seenApplied} marked seen`}
          {(report.ratingsApplied ?? 0) > 0 && `, ${report.ratingsApplied} ratings`}
          {(report.reviewsAdded ?? 0) > 0 && `, ${report.reviewsAdded} diary entries`}
          {`, ${report.skippedItems.length} skipped`}
        </p>
        {report.skippedItems.length > 0 && (
          <ul className="list-disc pl-4 space-y-0.5 text-orange-200/90">
            {report.skippedItems.slice(0, 8).map((s, idx) => (
              <li key={`${s.imdbId}-${idx}`}>
                <span className="font-mono">{s.imdbId || 'N/A'}</span>{' '}
                {s.title ? `(${s.title})` : ''} ({s.reason})
              </li>
            ))}
            {report.skippedItems.length > 8 && (
              <li>+{report.skippedItems.length - 8} more skipped</li>
            )}
          </ul>
        )}
      </div>
      <button
        type="button"
        onClick={onDismiss}
        className="shrink-0 rounded border border-[#FF7A00]/60 px-2 py-1 font-bold text-orange-200 hover:border-[#FFE600] hover:text-[#FFE600]"
      >
        Dismiss
      </button>
    </div>
  );
}
