import { ArrowLeft, X } from 'lucide-react';
import { useI18n } from '../i18n';
import { Modal } from './ui/Modal';
import { TmdbLogo } from './ui/TmdbLogo';

interface DataSourcesModalProps {
  onClose: () => void;
}

export function DataSourcesModal({ onClose }: DataSourcesModalProps) {
  const { t } = useI18n();
  const titleId = 'data-sources-modal-title';

  return (
    <Modal
      titleId={titleId}
      onClose={onClose}
      panelClassName="neo-panel-cyan max-w-lg"
    >
      <div className="flex items-center justify-between gap-3 border-b border-[#00E5FF]/25 pb-3 sm:items-start sm:gap-4">
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={onClose}
            aria-label={t('common.back')}
            className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-[#00E5FF]/40 bg-[#090118] text-purple-100 transition active:scale-95 hover:border-[#00E5FF] hover:text-[#00E5FF] sm:hidden"
          >
            <ArrowLeft className="h-5 w-5" aria-hidden="true" />
          </button>
          <div>
            <h2 id={titleId} className="font-display text-lg font-extrabold text-white">
              {t('dataSources.title')}
            </h2>
            <p className="mt-0.5 text-xs text-purple-200/75">
              {t('dataSources.subtitle')}
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label={t('dataSources.close')}
          className="hidden sm:inline-flex rounded border border-[#00E5FF]/40 bg-[#090118] p-1.5 text-purple-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54]"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>

      <div className="scrollbar-none mt-4 space-y-3.5 overflow-y-auto pr-1 text-xs leading-relaxed text-purple-100/90">
        <section className="rounded border border-[#00E5FF]/30 bg-[#090118]/80 p-3 space-y-1.5">
          <div className="flex items-center justify-between gap-2">
            <h3 className="font-bold text-[#00E5FF]">{t('dataSources.tmdbHeading')}</h3>
            <a
              href="https://www.themoviedb.org/"
              target="_blank"
              rel="noopener noreferrer"
              aria-label="TMDB"
              className="opacity-90 transition hover:opacity-100"
            >
              <TmdbLogo className="h-3 w-auto" />
            </a>
          </div>
          <p>{t('dataSources.tmdbBody')}</p>
          <p className="text-[11px] font-semibold text-purple-200/80">
            {t('app.footer.tmdbNotice')}
          </p>
        </section>

        <section className="rounded border border-[#FFE600]/30 bg-[#090118]/80 p-3 space-y-1">
          <h3 className="font-bold text-[#FFE600]">{t('dataSources.omdbHeading')}</h3>
          <p>{t('dataSources.omdbBody')}</p>
        </section>

        <section className="rounded border border-[#39FF14]/30 bg-[#090118]/80 p-3 space-y-1">
          <h3 className="font-bold text-[#39FF14]">{t('dataSources.andRollingHeading')}</h3>
          <p>{t('dataSources.andRollingBody')}</p>
        </section>

        <section className="rounded border border-purple-400/30 bg-[#090118]/80 p-3 space-y-1">
          <h3 className="font-bold text-purple-200">{t('dataSources.justWatchHeading')}</h3>
          <p>{t('dataSources.justWatchBody')}</p>
        </section>
      </div>

      <div className="mt-4 flex justify-end border-t border-[#00E5FF]/20 pt-3">
        <button
          type="button"
          onClick={onClose}
          className="rounded border border-[#00E5FF]/60 bg-[#090118] px-4 py-1.5 text-xs font-bold text-[#00E5FF] transition hover:bg-[#00E5FF]/15"
        >
          {t('dataSources.close')}
        </button>
      </div>
    </Modal>
  );
}
