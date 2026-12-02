import { useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';
import { SUPPORTED_LOCALES, useI18n } from '../../i18n';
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
  direction?: 'up' | 'down';
}

export function LocaleSwitcher({ direction = 'up' }: LocaleSwitcherProps) {
  const { locale, setLocale, t } = useI18n();
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  const ChevronIcon = direction === 'down' ? ChevronDown : ChevronUp;
  const menuPositionClass = direction === 'down' ? 'top-full mt-1.5' : 'bottom-full mb-1.5';

  useEffect(() => {
    if (!open) return;
    const handleClickOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', handleClickOutside);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  const FLAG_ICONS: Record<Locale, ReactNode> = {
    en: <UkFlagIcon />,
    ca: <EsteladaFlagIcon />,
  };

  const options = SUPPORTED_LOCALES.map((meta) => ({
    ...meta,
    fullName: meta.nativeName,
    icon: FLAG_ICONS[meta.code],
  }));

  const current = options.find((o) => o.code === locale) ?? options[0];

  return (
    <div ref={containerRef} className="relative inline-block">
      {open && (
        <div
          role="menu"
          aria-label={t('lang.switchLabel')}
          className={`absolute right-0 z-50 min-w-[132px] overflow-hidden rounded-md border border-[#00E5FF]/35 bg-[#0D0620] py-1 shadow-lg shadow-black/60 ${menuPositionClass}`}
        >
          {options.map((opt) => {
            const active = opt.code === locale;
            return (
              <button
                key={opt.code}
                type="button"
                role="menuitemradio"
                aria-checked={active}
                onClick={() => {
                  setLocale(opt.code);
                  setOpen(false);
                }}
                className={`flex w-full items-center gap-2 px-3 py-1.5 text-left text-xs font-medium transition-colors ${
                  active
                    ? 'bg-[#00E5FF]/15 text-[#00E5FF]'
                    : 'text-purple-200/80 hover:bg-white/5 hover:text-white'
                }`}
              >
                {opt.icon}
                <span>{opt.fullName}</span>
              </button>
            );
          })}
        </div>
      )}

      <button
        type="button"
        onClick={() => setOpen((prev) => !prev)}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={t('lang.switchLabel')}
        className="inline-flex items-center gap-1.5 rounded-md border border-purple-500/35 bg-[#0D0620]/90 px-2.5 py-1.5 text-xs font-medium text-purple-200/85 transition-colors hover:border-[#00E5FF]/50 hover:text-white"
      >
        {current.icon}
        <span>{current.fullName}</span>
        <ChevronIcon className={`h-3.5 w-3.5 transition-transform ${open ? 'rotate-180' : ''}`} />
      </button>
    </div>
  );
}
