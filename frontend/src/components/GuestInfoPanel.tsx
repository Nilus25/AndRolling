import { Check, LogIn, Ticket, Tv, UserPlus } from 'lucide-react';
import { useI18n } from '../i18n';
import type { PwaState } from '../hooks/usePwa';
import { InstallAppAction } from './ui/InstallAppAction';

interface GuestInfoPanelProps {
  onOpenAuth: (mode: 'login' | 'register') => void;
  onOpenWatchSettings?: () => void;
  watchRegion?: string;
  pwa?: Pick<PwaState, 'canInstall' | 'isStandalone' | 'showIosInstallTip' | 'promptInstall'>;
}

export function GuestInfoPanel({ onOpenAuth, onOpenWatchSettings, watchRegion, pwa }: GuestInfoPanelProps) {
  const { t } = useI18n();
  return (
    <div className="neo-panel-green p-4 space-y-3">
      <div className="flex items-center gap-2 border-b border-[#39FF14]/30 pb-2 font-display text-sm font-bold text-[#39FF14]">
        <Ticket className="h-4 w-4 shrink-0 text-[#39FF14]" aria-hidden="true" />
        <span>{t('profile.guestLabel')}</span>
      </div>

      <p className="text-xs leading-relaxed text-green-100/85">
        {t('guest.infoBody')}
      </p>

      <div className="space-y-1.5 border-t border-[#39FF14]/25 pt-2.5">
        <p className="font-mono text-[10px] font-bold uppercase tracking-wider text-green-300/80">
          {t('guest.unlockHeading')}
        </p>
        <ul className="space-y-1.5 text-xs text-green-100/90">
          {(['guest.unlock1', 'guest.unlock2', 'guest.unlock3', 'guest.unlock4'] as const).map((key) => (
            <li key={key} className="flex items-start gap-1.5">
              <Check className="mt-0.5 h-3.5 w-3.5 shrink-0 text-[#39FF14]" aria-hidden="true" />
              <span>{t(key)}</span>
            </li>
          ))}
        </ul>
      </div>

      <div className="space-y-2 border-t border-[#39FF14]/25 pt-3">
        <button
          type="button"
          onClick={() => onOpenAuth('register')}
          className="inline-flex w-full items-center justify-center gap-1.5 rounded border-2 border-[#39FF14] bg-[#39FF14] px-3 py-2 text-xs font-extrabold text-[#090118] transition hover:brightness-110"
        >
          <UserPlus className="h-3.5 w-3.5" aria-hidden="true" />
          <span>{t('auth.registerTab')}</span>
        </button>
        <button
          type="button"
          onClick={() => onOpenAuth('login')}
          className="inline-flex w-full items-center justify-center gap-1.5 rounded border-2 border-[#39FF14]/50 bg-[#090118] px-3 py-1.5 text-xs font-bold text-green-200 transition hover:border-[#39FF14] hover:text-[#39FF14]"
        >
          <LogIn className="h-3.5 w-3.5" aria-hidden="true" />
          <span>{t('auth.loginTab')}</span>
        </button>
        {onOpenWatchSettings && (
          <button
            type="button"
            onClick={onOpenWatchSettings}
            className="inline-flex w-full items-center justify-center gap-1.5 rounded border border-[#00E5FF]/50 bg-[#090118] px-3 py-1.5 text-xs font-bold text-[#00E5FF] transition hover:border-[#00E5FF]"
          >
            <Tv className="h-3.5 w-3.5" aria-hidden="true" />
            <span>
              {t('guest.streamingSettings')}
              {watchRegion ? ` (${watchRegion})` : ''}
            </span>
          </button>
        )}
        {pwa && <InstallAppAction pwa={pwa} variant="sidebar" />}
      </div>
    </div>
  );
}
