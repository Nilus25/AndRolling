import { RefreshCw, X } from 'lucide-react';
import { useI18n } from '../../i18n';

interface PwaUpdateToastProps {
  visible: boolean;
  onReload: () => void;
  onDismiss: () => void;
}

export function PwaUpdateToast({ visible, onReload, onDismiss }: PwaUpdateToastProps) {
  const { t } = useI18n();

  if (!visible) return null;

  return (
    <div
      role="status"
      aria-live="polite"
      className="pointer-events-none fixed inset-x-0 bottom-[calc(env(safe-area-inset-bottom)+4.75rem)] z-[65] flex justify-center px-4 lg:bottom-6"
    >
      <div className="pointer-events-auto flex w-full max-w-md items-center gap-2 neo-toast py-1.5 pl-4 pr-1.5 text-xs font-semibold text-white">
        <span className="min-w-0 flex-1 truncate">{t('pwa.updateReady')}</span>
        <button
          type="button"
          onClick={onReload}
          className="inline-flex min-h-11 shrink-0 items-center justify-center gap-1.5 rounded-full border-2 border-[#39FF14]/85 bg-[#07240D] px-4 font-extrabold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118]"
        >
          <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
          <span>{t('pwa.reload')}</span>
        </button>
        <button
          type="button"
          onClick={onDismiss}
          aria-label={t('pwa.dismissUpdate')}
          className="inline-flex min-h-11 min-w-11 shrink-0 items-center justify-center rounded-full text-purple-200/80 transition hover:bg-purple-500/20 hover:text-white"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>
    </div>
  );
}
