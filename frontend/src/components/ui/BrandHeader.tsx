import { Clapperboard } from 'lucide-react';
import { ClapperStripes } from './ClapperStripes';

interface BrandHeaderProps {
  compact?: boolean;
  clapper?: boolean;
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
        <Clapperboard className="h-6 w-6 neon-tube-icon-green" aria-hidden="true" />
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
