import { Clapperboard } from 'lucide-react';

interface BrandHeaderProps {
  compact?: boolean;
}

export function BrandHeader({ compact = false }: BrandHeaderProps) {
  return (
    <header
      className={`flex items-center gap-3.5 border-b-2 border-[#B5179E]/60 bg-[#0D031F] ${
        compact ? 'px-5 py-4' : 'px-6 py-5'
      }`}
    >
      <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded border-2 bg-[#090118] neon-tube-box-green">
        <Clapperboard className="h-6 w-6 neon-tube-icon-green" aria-hidden="true" />
      </div>
      <div>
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
