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
      <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded border-2 border-[#39FF14] bg-[#090118] text-[#39FF14] shadow-[0_0_16px_rgba(57,255,20,0.5)]">
        <Clapperboard className="h-6 w-6" aria-hidden="true" />
      </div>
      <div>
        <h1
          className={`font-display font-extrabold tracking-tight text-[#39FF14] drop-shadow-[0_0_12px_rgba(57,255,20,0.55)] ${
            compact ? 'text-2xl sm:text-3xl' : 'text-2xl'
          }`}
        >
          AndRolling
        </h1>
        <p className="text-xs font-semibold text-[#FF1E8A] drop-shadow-[0_0_8px_rgba(255,30,138,0.45)]">
          Spin your watchlist. Watch something already.
        </p>
      </div>
    </header>
  );
}
