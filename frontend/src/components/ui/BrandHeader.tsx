import { Clapperboard } from 'lucide-react';

interface BrandHeaderProps {
  compact?: boolean;
  clapper?: boolean;
}

const CLAPPER_STRIPES = Array.from({ length: 14 }, (_, idx) => idx);

export function BrandHeader({ compact = false, clapper = false }: BrandHeaderProps) {
  return (
    <header
      className={`relative flex items-center gap-3.5 border-b-2 border-[#D946EF]/50 bg-[#0D031F] ${
        compact ? 'px-5 py-4' : 'px-6 py-5'
      }`}
    >
      {clapper && (
        <>
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 overflow-hidden [mask-image:linear-gradient(to_right,transparent_0%,transparent_34%,black_58%,black_100%)]"
          >
            <div className="flex h-full gap-9 pl-6 origin-bottom skew-x-[26deg]">
              {CLAPPER_STRIPES.map((idx) => (
                <div key={idx} className="h-full w-7 shrink-0 bg-[#D946EF]/[0.13]" />
              ))}
            </div>
          </div>
          <svg
            aria-hidden="true"
            viewBox="0 0 18 34"
            className="pointer-events-none absolute left-0 bottom-[-1px] z-20 h-[34px] w-[18px] translate-y-1/2"
          >
            <path
              d="M 0 1 L 15 17 L 0 33 Z"
              fill="#1C093B"
              stroke="#D946EF"
              strokeOpacity="0.65"
              strokeWidth="1.5"
              strokeLinejoin="round"
            />
            <circle cx="4.5" cy="11" r="1.4" fill="#D946EF" fillOpacity="0.75" />
            <circle cx="9.5" cy="17" r="1.4" fill="#D946EF" fillOpacity="0.75" />
            <circle cx="4.5" cy="23" r="1.4" fill="#D946EF" fillOpacity="0.75" />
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
