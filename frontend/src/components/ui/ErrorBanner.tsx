import { X } from 'lucide-react';

interface ErrorBannerProps {
  message: string;
  onDismiss?: () => void;
  compact?: boolean;
}

export function ErrorBanner({ message, onDismiss, compact = false }: ErrorBannerProps) {
  return (
    <div
      role="alert"
      className={`flex items-start justify-between gap-3 rounded border-2 border-[#FF2E54] bg-[#290510] font-bold text-rose-200 ${
        compact ? 'px-3 py-2 text-xs font-semibold' : 'px-4 py-3 text-xs shadow-[4px_4px_0px_#FF2E54]'
      }`}
    >
      <span>{message}</span>
      {onDismiss && (
        <button
          type="button"
          onClick={onDismiss}
          aria-label="Dismiss error"
          className="shrink-0 rounded p-0.5 text-rose-200/80 hover:bg-white/10 hover:text-white"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      )}
    </div>
  );
}
