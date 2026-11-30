import { ClapperStripes } from './ClapperStripes';

interface BrandHeaderProps {
  compact?: boolean;
  clapper?: boolean;
}

function BrandMark() {
  return (
    <svg viewBox="0 0 64 64" fill="none" className="h-7 w-7" aria-hidden="true">
      <defs>
        <filter id="brand-glow-frame" x="-25%" y="-25%" width="150%" height="150%">
          <feGaussianBlur stdDeviation="1.8" result="blur" />
          <feMerge>
            <feMergeNode in="blur" />
            <feMergeNode in="SourceGraphic" />
          </feMerge>
        </filter>
        <filter id="brand-glow-play" x="-40%" y="-40%" width="180%" height="180%">
          <feGaussianBlur stdDeviation="2.4" result="blur" />
          <feMerge>
            <feMergeNode in="blur" />
            <feMergeNode in="SourceGraphic" />
          </feMerge>
        </filter>
      </defs>

      <rect x="2" y="8" width="60" height="10" rx="2" fill="#D946EF" />
      <rect x="7" y="10.5" width="6" height="5" rx="1" fill="#090118" />
      <rect x="18" y="10.5" width="6" height="5" rx="1" fill="#090118" />
      <rect x="29" y="10.5" width="6" height="5" rx="1" fill="#090118" />
      <rect x="40" y="10.5" width="6" height="5" rx="1" fill="#090118" />
      <rect x="51" y="10.5" width="6" height="5" rx="1" fill="#090118" />

      <rect x="2" y="46" width="60" height="10" rx="2" fill="#D946EF" />
      <rect x="7" y="48.5" width="6" height="5" rx="1" fill="#090118" />
      <rect x="18" y="48.5" width="6" height="5" rx="1" fill="#090118" />
      <rect x="29" y="48.5" width="6" height="5" rx="1" fill="#090118" />
      <rect x="40" y="48.5" width="6" height="5" rx="1" fill="#090118" />
      <rect x="51" y="48.5" width="6" height="5" rx="1" fill="#090118" />

      <g filter="url(#brand-glow-frame)">
        <rect x="6" y="18" width="52" height="28" rx="2" stroke="#D946EF" strokeWidth="3.6" />
        <rect x="6" y="18" width="52" height="28" rx="2" stroke="#F5C2FF" strokeWidth="1.4" />
      </g>

      <g filter="url(#brand-glow-play)">
        <polygon
          points="25,23.5 25,40.5 41,32"
          fill="#39FF14"
          fillOpacity="0.16"
          stroke="#39FF14"
          strokeWidth="4.6"
          strokeLinejoin="round"
        />
        <polygon
          points="25,23.5 25,40.5 41,32"
          fill="none"
          stroke="#EEFFE8"
          strokeWidth="2"
          strokeLinejoin="round"
        />
      </g>
    </svg>
  );
}

export function BrandHeader({ compact = false, clapper = false }: BrandHeaderProps) {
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

      <div className="relative z-10 flex h-11 w-11 shrink-0 items-center justify-center rounded border-2 bg-[#090118] neon-tube-box-green">
        <BrandMark />
      </div>
      <div className="relative z-10">
        <h1
          className={`font-neon font-normal tracking-wide neon-tube-green ${
            compact ? 'text-2xl sm:text-3xl' : 'text-2xl'
          }`}
        >
          AndRolling
        </h1>
        <p className="text-xs font-semibold neon-tube-pink">
          Spin your watchlist. Watch something already.
        </p>
      </div>
    </header>
  );
}
