import { useI18n } from '../../i18n';
import { ClapperStripes } from './ClapperStripes';

interface BrandHeaderProps {
  compact?: boolean;
  clapper?: boolean;
}

function BrandMark() {
  return (
    <svg viewBox="0 0 64 64" fill="none" className="h-8 w-8" aria-hidden="true">
      <defs>
        <mask id="brand-film-cutouts">
          <rect x="2" y="7" width="60" height="50" rx="0.8" fill="#FFFFFF" />
          <rect x="5.75" y="9.5" width="5.5" height="7" rx="1.2" fill="#000000" />
          <rect x="17.5" y="9.5" width="5.5" height="7" rx="1.2" fill="#000000" />
          <rect x="29.25" y="9.5" width="5.5" height="7" rx="1.2" fill="#000000" />
          <rect x="41" y="9.5" width="5.5" height="7" rx="1.2" fill="#000000" />
          <rect x="52.75" y="9.5" width="5.5" height="7" rx="1.2" fill="#000000" />

          <rect x="5.75" y="47.5" width="5.5" height="7" rx="1.2" fill="#000000" />
          <rect x="17.5" y="47.5" width="5.5" height="7" rx="1.2" fill="#000000" />
          <rect x="29.25" y="47.5" width="5.5" height="7" rx="1.2" fill="#000000" />
          <rect x="41" y="47.5" width="5.5" height="7" rx="1.2" fill="#000000" />
          <rect x="52.75" y="47.5" width="5.5" height="7" rx="1.2" fill="#000000" />

          <rect x="5" y="19" width="54" height="26" rx="2.2" fill="#000000" />
        </mask>

        <filter id="brand-glow-play" filterUnits="userSpaceOnUse" x="0" y="0" width="64" height="64">
          <feDropShadow dx="0" dy="0" stdDeviation="1" floodColor="#39FF14" floodOpacity="1" />
          <feDropShadow dx="0" dy="0" stdDeviation="2.4" floodColor="#39FF14" floodOpacity="0.9" />
          <feDropShadow dx="0" dy="0" stdDeviation="5" floodColor="#39FF14" floodOpacity="0.55" />
        </filter>
      </defs>

      <rect x="2" y="7" width="60" height="50" rx="0.8" fill="#A855F7" mask="url(#brand-film-cutouts)" />

      <g filter="url(#brand-glow-play)">
        <polygon
          points="27,23.5 27,40.5 42,32"
          fill="#39FF14"
          fillOpacity="0.1"
          stroke="#EEFFE8"
          strokeWidth="2.4"
          strokeLinejoin="round"
        />
      </g>
    </svg>
  );
}

export function BrandHeader({ compact = false, clapper = false }: BrandHeaderProps) {
  const { t } = useI18n();
  return (
    <header
      className={`relative flex items-center gap-3.5 border-b-2 border-[#D946EF]/50 bg-[#0D031F] ${
        clapper ? 'min-h-[74px] px-5 py-3' : compact ? 'px-5 py-4' : 'px-6 py-5'
      }`}
    >
      {clapper && (
        <>
          <ClapperStripes direction="top" />
          <svg
            aria-hidden="true"
            viewBox="0 0 18 34"
            className="pointer-events-none absolute left-0 bottom-[-1px] z-20 h-[34px] w-[18px] translate-y-1/2"
          >
            <path d="M 0 1 L 15 17 L 0 33 Z" fill="#0D031F" />
            <path
              d="M 0 1 L 15 17 L 0 33 Z"
              fill="#D946EF"
              fillOpacity="0.22"
              stroke="#D946EF"
              strokeOpacity="0.55"
              strokeWidth="1.5"
              strokeLinejoin="round"
            />
          </svg>
        </>
      )}

      <div className="relative z-10 flex h-11 w-11 shrink-0 items-center justify-center rounded border-2 bg-[#090118] neon-tube-box-pink">
        <BrandMark />
      </div>
      <div className="relative z-10">
        <h1
          className={`font-marquee uppercase font-normal leading-none tracking-[0.08em] neon-tube-marquee ${
            compact ? 'text-[26px] sm:text-[32px]' : 'text-[26px]'
          }`}
        >
          And... Rolling
          <span className="sr-only">!</span>
          <svg
            aria-hidden="true"
            viewBox="0 0 8 24"
            className="ml-[0.06em] inline-block h-[0.76em] w-auto align-baseline overflow-visible [filter:drop-shadow(0_0_2px_#7CFF5C)_drop-shadow(0_0_7px_#39FF14)_drop-shadow(0_0_16px_rgba(57,255,20,0.85))]"
          >
            <line
              x1="4"
              y1="1"
              x2="4"
              y2="17.8"
              stroke="#DCFFD0"
              strokeWidth="1.65"
              strokeLinecap="round"
            />
            <circle cx="4" cy="22.4" r="1.15" fill="#DCFFD0" />
          </svg>
        </h1>
        <p className="text-xs font-semibold neon-tube-pink">
          {t('app.tagline')}
        </p>
      </div>
    </header>
  );
}
