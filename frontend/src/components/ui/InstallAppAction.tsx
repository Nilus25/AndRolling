import { useState } from 'react';
import { Check, Share, Smartphone } from 'lucide-react';
import { useI18n } from '../../i18n';
import type { PwaState } from '../../hooks/usePwa';

interface InstallAppActionProps {
  pwa: Pick<PwaState, 'canInstall' | 'isStandalone' | 'showIosInstallTip' | 'promptInstall'>;
  variant?: 'sidebar' | 'settings';
}

export function InstallAppAction({ pwa, variant = 'sidebar' }: InstallAppActionProps) {
  const { t } = useI18n();
  const [iosTipExpanded, setIosTipExpanded] = useState(false);

  if (variant === 'settings' && pwa.isStandalone) {
    return (
      <section className="flex items-center justify-between gap-3 rounded-lg border border-purple-500/30 bg-[#090118]/75 p-4">
        <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
          <Smartphone className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>{t('pwa.installSectionTitle')}</span>
        </div>
        <span className="inline-flex items-center gap-1 text-[11px] font-bold text-[#39FF14]">
          <Check className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>{t('pwa.installedLabel')}</span>
        </span>
      </section>
    );
  }

  if (pwa.isStandalone || (!pwa.canInstall && !pwa.showIosInstallTip)) {
    return null;
  }

  const handleClick = () => {
    if (pwa.canInstall) {
      void pwa.promptInstall();
    } else if (pwa.showIosInstallTip) {
      setIosTipExpanded((prev) => !prev);
    }
  };

  if (variant === 'settings') {
    return (
      <section className="space-y-2.5 rounded-lg border border-purple-500/30 bg-[#090118]/75 p-4">
        <div className="flex items-center justify-between gap-3">
          <div className="min-w-0 space-y-0.5">
            <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
              <Smartphone className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>{t('pwa.installSectionTitle')}</span>
            </div>
            <p className="text-[11px] text-purple-200/70">{t('pwa.installDesc')}</p>
          </div>
          <button
            type="button"
            onClick={handleClick}
            aria-expanded={!pwa.canInstall && pwa.showIosInstallTip ? iosTipExpanded : undefined}
            className="inline-flex min-h-[38px] shrink-0 items-center justify-center gap-1.5 rounded border border-[#00E5FF]/60 bg-[#061326] px-3 py-1.5 text-xs font-extrabold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF] hover:text-[#090118]"
          >
            {!pwa.canInstall && pwa.showIosInstallTip ? (
              <Share className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            ) : (
              <Smartphone className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            )}
            <span>{t('pwa.installButton')}</span>
          </button>
        </div>
        {iosTipExpanded && !pwa.canInstall && pwa.showIosInstallTip && (
          <p className="rounded border border-[#00E5FF]/35 bg-[#14062B] px-3 py-2 text-[11px] font-medium text-cyan-100">
            {t('pwa.iosInstallHint')}
          </p>
        )}
      </section>
    );
  }

  return (
    <div className="space-y-2">
      <button
        type="button"
        onClick={handleClick}
        aria-expanded={!pwa.canInstall && pwa.showIosInstallTip ? iosTipExpanded : undefined}
        className="inline-flex min-h-[38px] w-full items-center justify-center gap-1.5 rounded border border-[#00E5FF]/55 bg-[#090118] px-3 py-1.5 text-xs font-bold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/10 sm:min-h-[34px]"
      >
        {!pwa.canInstall && pwa.showIosInstallTip ? (
          <Share className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
        ) : (
          <Smartphone className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
        )}
        <span>{t('pwa.installButton')}</span>
      </button>
      {iosTipExpanded && !pwa.canInstall && pwa.showIosInstallTip && (
        <p className="rounded border border-[#00E5FF]/35 bg-[#090118] px-2.5 py-2 text-[11px] leading-relaxed text-cyan-100/90">
          {t('pwa.iosInstallHint')}
        </p>
      )}
    </div>
  );
}
