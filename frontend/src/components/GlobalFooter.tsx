import { useState } from 'react';
import { useI18n, withLangParam } from '../i18n';
import { DataSourcesModal } from './DataSourcesModal';
import { LocaleSwitcher } from './ui/LocaleSwitcher';
import { TmdbLogo } from './ui/TmdbLogo';

interface GlobalFooterProps {
  showCommitHash?: boolean;
  className?: string;
}

export function GlobalFooter({
  showCommitHash = false,
  className = 'mt-8 pb-2 text-center font-mono text-[11px] tracking-wider text-[#FF8DC7]/55',
}: GlobalFooterProps) {
  const { locale, t } = useI18n();
  const [dataSourcesOpen, setDataSourcesOpen] = useState(false);

  const versionLabel =
    typeof __APP_VERSION__ !== 'undefined'
      ? showCommitHash && typeof __GIT_COMMIT__ !== 'undefined'
        ? `v${__APP_VERSION__}:${__GIT_COMMIT__}`
        : `v${__APP_VERSION__}`
      : 'vdev';

  return (
    <>
      <footer className={className}>
        <div className="flex flex-wrap items-center justify-center gap-x-2 gap-y-1">
          <span>{versionLabel}</span>
          <span className="opacity-60">&middot;</span>
          <a
            href={withLangParam(locale === 'ca' ? '/ca/help' : '/help', locale)}
            className="text-[#00E5FF]/80 underline decoration-[#00E5FF]/40 underline-offset-2 transition hover:text-[#FFE600] hover:decoration-[#FFE600]"
          >
            {t('app.footer.helpLink')}
          </a>
          <span className="opacity-60">&middot;</span>
          <button
            type="button"
            onClick={() => setDataSourcesOpen(true)}
            className="text-[#00E5FF]/80 underline decoration-[#00E5FF]/40 underline-offset-2 transition hover:text-[#FFE600] hover:decoration-[#FFE600]"
          >
            {t('app.footer.aboutDataSources')}
          </button>
        </div>

        <div className="mt-2.5 flex flex-wrap items-center justify-center gap-2 font-sans text-[11px] tracking-normal text-purple-200/65">
          <a
            href="https://www.themoviedb.org/"
            target="_blank"
            rel="noopener noreferrer"
            aria-label="TMDB"
            className="inline-flex items-center opacity-85 transition hover:opacity-100"
          >
            <TmdbLogo className="h-2.5 w-auto" />
          </a>
          <span>{t('app.footer.tmdbNotice')}</span>
        </div>

        <div className="mt-2.5 flex justify-center">
          <LocaleSwitcher />
        </div>
      </footer>

      {dataSourcesOpen && <DataSourcesModal onClose={() => setDataSourcesOpen(false)} />}
    </>
  );
}
