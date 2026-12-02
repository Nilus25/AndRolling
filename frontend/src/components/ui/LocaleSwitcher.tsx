import type { ReactNode } from 'react';
import { useI18n } from '../../i18n';
import type { Locale } from '../../i18n';

function UkFlagIcon() {
  return (
    <svg
      width="16"
      height="12"
      viewBox="0 0 60 36"
      aria-hidden="true"
      className="shrink-0 rounded-[2px] border border-white/15"
    >
      <clipPath id="uk-clip">
        <rect width="60" height="36" rx="2" />
      </clipPath>
      <g clipPath="url(#uk-clip)">
        <rect width="60" height="36" fill="#012169" />
        <path d="M0,0 L60,36 M60,0 L0,36" stroke="#FFFFFF" strokeWidth="7" />
        <path d="M0,0 L60,36 M60,0 L0,36" stroke="#C8102E" strokeWidth="4" />
        <path d="M30,0 V36 M0,18 H60" stroke="#FFFFFF" strokeWidth="11" />
        <path d="M30,0 V36 M0,18 H60" stroke="#C8102E" strokeWidth="6.5" />
      </g>
    </svg>
  );
}

function EsteladaFlagIcon() {
  return (
    <svg
      width="16"
      height="12"
      viewBox="0 0 60 36"
      aria-hidden="true"
      className="shrink-0 rounded-[2px] border border-white/15"
    >
      <rect width="60" height="36" fill="#FCDD09" />
      <rect y="4" width="60" height="4" fill="#DA121A" />
      <rect y="12" width="60" height="4" fill="#DA121A" />
      <rect y="20" width="60" height="4" fill="#DA121A" />
      <rect y="28" width="60" height="4" fill="#DA121A" />
      <polygon points="0,0 28,18 0,36" fill="#0F47AF" />
      <polygon
        points="10,11.5 11.6,16.2 16.5,16.2 12.5,19.1 14,23.8 10,20.9 6,23.8 7.5,19.1 3.5,16.2 8.4,16.2"
        fill="#FFFFFF"
      />
    </svg>
  );
}

interface LocaleSwitcherProps {
  compact?: boolean;
}

export function LocaleSwitcher({ compact = false }: LocaleSwitcherProps) {
  const { locale, setLocale, t } = useI18n();

  const options: { code: Locale; label: string; icon: ReactNode }[] = [
    { code: 'en', label: t('lang.en'), icon: <UkFlagIcon /> },
    { code: 'ca', label: t('lang.ca'), icon: <EsteladaFlagIcon /> },
  ];

  return (
    <div
      role="group"
      aria-label={t('lang.switchLabel')}
      className="inline-flex items-center rounded-md border border-[#00E5FF]/35 bg-[#090118]/80 p-0.5"
    >
      {options.map((opt) => {
        const active = locale === opt.code;
        return (
          <button
            key={opt.code}
            type="button"
            onClick={() => setLocale(opt.code)}
            aria-pressed={active}
            className={`inline-flex items-center gap-1.5 rounded px-2 py-1 text-xs font-medium transition-colors ${
              active
                ? 'bg-[#00E5FF]/20 text-[#00E5FF]'
                : 'text-purple-200/75 hover:text-white'
            } ${compact ? 'px-1.5 py-0.5' : ''}`}
          >
            {opt.icon}
            <span>{opt.label}</span>
          </button>
        );
      })}
    </div>
  );
}
