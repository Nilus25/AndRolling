import { useEffect, useMemo, useRef, useState } from 'react';
import { Star } from 'lucide-react';
import { useI18n } from '../i18n';
import type { MediaItemResponse } from '../types/api';
import { SPIN_COMPLETE_MS, SPIN_TRANSITION_MS } from '../utils/constants';

interface FilmstripReelProps {
  candidates: MediaItemResponse[];
  winner: MediaItemResponse;
  spinKey: number;
  onSpinComplete: () => void;
}

const CELL_WIDTH = 176;
const CELL_GAP = 8;
const STEP = CELL_WIDTH + CELL_GAP;
const WINNER_INDEX = 18;
const TOTAL_FRAMES = 24;

const REEL_POCKET_PALETTE = [
  {
    card: 'border-[#39FF14]/55',
    badge: 'border-[#39FF14]/70 text-[#39FF14]',
  },
  {
    card: 'border-[#00E5FF]/55',
    badge: 'border-[#00E5FF]/70 text-[#00E5FF]',
  },
  {
    card: 'border-[#FF1E8A]/55',
    badge: 'border-[#FF1E8A]/70 text-[#FF5CA8]',
  },
  {
    card: 'border-[#FF7A00]/55',
    badge: 'border-[#FF7A00]/70 text-[#FF9E44]',
  },
] as const;

function createSeededRandom(seed: number): () => number {
  let state = (seed >>> 0) || 1;
  return () => {
    state = (state + 0x6d2b79f5) >>> 0;
    let t = Math.imul(state ^ (state >>> 15), 1 | state);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function prefersReducedMotion(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  );
}

export function FilmstripReel({ candidates, winner, spinKey, onSpinComplete }: FilmstripReelProps) {
  const { translateMediaType } = useI18n();
  const containerRef = useRef<HTMLDivElement>(null);
  const [offsetX, setOffsetX] = useState(0);
  const [animating, setAnimating] = useState(false);

  const onSpinCompleteRef = useRef(onSpinComplete);
  useEffect(() => {
    onSpinCompleteRef.current = onSpinComplete;
  }, [onSpinComplete]);

  const frames = useMemo(() => {
    const pool = candidates.length > 0 ? candidates : [winner];
    const nextRand = createSeededRandom(spinKey);
    const strip: MediaItemResponse[] = [];
    for (let i = 0; i < TOTAL_FRAMES; i++) {
      if (i === WINNER_INDEX) {
        strip.push(winner);
      } else {
        const pick = pool[Math.floor(nextRand() * pool.length)];
        strip.push(pick);
      }
    }
    return strip;
  }, [candidates, winner, spinKey]);

  useEffect(() => {
    if (prefersReducedMotion()) {
      const immediateTimer = window.setTimeout(() => {
        onSpinCompleteRef.current();
      }, 0);
      return () => window.clearTimeout(immediateTimer);
    }

    let innerFrameId = 0;
    const outerFrameId = requestAnimationFrame(() => {
      setAnimating(false);
      setOffsetX(0);
      innerFrameId = requestAnimationFrame(() => {
        const containerWidth = containerRef.current?.clientWidth ?? 480;
        const targetCenter = WINNER_INDEX * STEP + CELL_WIDTH / 2;
        const targetOffset = targetCenter - containerWidth / 2;
        setAnimating(true);
        setOffsetX(Math.max(0, targetOffset));
      });
    });

    const timer = window.setTimeout(() => {
      onSpinCompleteRef.current();
    }, SPIN_COMPLETE_MS);

    return () => {
      cancelAnimationFrame(outerFrameId);
      cancelAnimationFrame(innerFrameId);
      window.clearTimeout(timer);
    };
  }, [spinKey]);

  return (
    <div className="overflow-hidden rounded-md border-2 border-[#FFE600]/80 bg-[#080400] shadow-[0_0_24px_rgba(255,230,0,0.28)]">
      <div ref={containerRef} className="relative overflow-hidden">
        <div className="pointer-events-none absolute inset-y-0 left-1/2 z-20 w-0.5 -translate-x-1/2 bg-[#FFE600] shadow-[0_0_12px_#FFE600]" />
        <div className="pointer-events-none absolute left-1/2 top-0.5 z-20 -translate-x-1/2 text-[10px] font-black text-[#FFE600] drop-shadow-[0_0_6px_#FFE600]">
          ▼
        </div>
        <div className="pointer-events-none absolute inset-y-0 left-0 z-10 w-10 bg-gradient-to-r from-[#080400] to-transparent" />
        <div className="pointer-events-none absolute inset-y-0 right-0 z-10 w-10 bg-gradient-to-l from-[#080400] to-transparent" />

        <div
          style={{
            width: `${TOTAL_FRAMES * STEP}px`,
            transform: `translate3d(-${offsetX}px, 0, 0)`,
            transition: animating
              ? `transform ${SPIN_TRANSITION_MS}ms cubic-bezier(0.08, 0.88, 0.12, 1)`
              : 'none',
          }}
        >
          <div className="film-sprockets-x border-b border-[#FFE600]/35" />

          <div className="flex py-3" style={{ gap: `${CELL_GAP}px` }}>
            {frames.map((item, idx) => {
              const isWinner = idx === WINNER_INDEX;
              const palette = REEL_POCKET_PALETTE[idx % REEL_POCKET_PALETTE.length];
              return (
                <div
                  key={`${item.id}-${idx}`}
                  style={{ width: `${CELL_WIDTH}px` }}
                  className={`shrink-0 rounded border-2 bg-[#090118] p-2.5 ${
                    isWinner
                      ? 'border-[#FFE600] shadow-[0_0_16px_rgba(255,230,0,0.55)]'
                      : palette.card
                  }`}
                >
                  <div className="mb-1 flex items-center justify-between text-[10px] font-mono font-bold">
                    <span
                      className={`rounded border px-1 ${
                        isWinner ? 'border-[#FFE600] bg-[#FFE600]/15 text-[#FFE600]' : palette.badge
                      }`}
                    >
                      #{String(idx + 1).padStart(2, '0')}
                    </span>
                    {item.rating !== null && (
                      <span className="inline-flex items-center gap-0.5 text-[#FFE600]">
                        <Star className="h-2.5 w-2.5 fill-[#FFE600]" />
                        {item.rating}
                      </span>
                    )}
                  </div>
                  <div className="truncate font-display text-xs font-extrabold text-white">
                    {item.title}
                  </div>
                  <div className="truncate text-[10px] text-purple-200/75">
                    {item.releaseYear ?? '—'} &middot; {translateMediaType(item.mediaType)}
                  </div>
                </div>
              );
            })}
          </div>

          <div className="film-sprockets-x border-t border-[#FFE600]/35" />
        </div>
      </div>
    </div>
  );
}
