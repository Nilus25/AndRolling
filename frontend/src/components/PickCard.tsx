import { Check, Clock, ExternalLink, Eye, Film, History, Play, Star, Ticket, Tv, Users } from 'lucide-react';
import { useI18n } from '../i18n';
import { telemetry } from '../telemetry';
import type { SpinHistoryEntry } from '../hooks/useRoulette';
import type { MediaItemResponse } from '../types/api';
import {
  formatRuntime,
  formatVotes,
  isEpisodicMediaType,
  sanitizeExternalUrl,
} from '../utils/formatters';
import { FilmstripReel } from './FilmstripReel';

function FilmReelIcon({ className, spinning = false }: { className?: string; spinning?: boolean }) {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      className={className}
      aria-hidden="true"
    >
      <defs>
        <mask id="androlling-reel-mask">
          <rect width="24" height="24" fill="black" />
          <circle cx="11.5" cy="11.5" r="9.5" fill="white" />
          <circle cx="11.5" cy="11.5" r="1.65" fill="black" />
          {[0, 90, 180, 270].map((angle) => (
            <path
              key={angle}
              d="M 10.1 8.4 A 3.4 3.4 0 0 1 12.9 8.4 L 14.9 6.0 A 6.6 6.6 0 0 0 8.1 6.0 Z"
              fill="black"
              stroke="black"
              strokeWidth="1.2"
              strokeLinejoin="round"
              transform={`rotate(${angle} 11.5 11.5)`}
            />
          ))}
        </mask>
      </defs>
      <g
        style={{ transformOrigin: '11.5px 11.5px' }}
        className={spinning ? 'animate-spin' : undefined}
      >
        <circle cx="11.5" cy="11.5" r="9.5" fill="currentColor" mask="url(#androlling-reel-mask)" />
      </g>
      <path
        d="M 11.5 19.8 H 21.5"
        stroke="currentColor"
        strokeWidth="2.4"
        strokeLinecap="round"
      />
    </svg>
  );
}

const MARQUEE_SLOT_STYLES = [
  {
    idle: 'border-[#FFE600]/65 bg-[#13052B] text-[#FFE600] hover:bg-[#FFE600]/15',
    active: 'border-[#FFE600] bg-[#FFE600]/20 text-[#FFE600] shadow-[0_0_12px_rgba(255,230,0,0.35)]',
  },
  {
    idle: 'border-[#39FF14]/65 bg-[#13052B] text-[#39FF14] hover:bg-[#39FF14]/15',
    active: 'border-[#39FF14] bg-[#39FF14]/20 text-[#39FF14] shadow-[0_0_12px_rgba(57,255,20,0.35)]',
  },
  {
    idle: 'border-[#00E5FF]/65 bg-[#13052B] text-[#00E5FF] hover:bg-[#00E5FF]/15',
    active: 'border-[#00E5FF] bg-[#00E5FF]/20 text-[#00E5FF] shadow-[0_0_12px_rgba(0,229,255,0.35)]',
  },
  {
    idle: 'border-[#FF1E8A]/65 bg-[#13052B] text-[#FF5CA8] hover:bg-[#FF1E8A]/15',
    active: 'border-[#FF1E8A] bg-[#FF1E8A]/20 text-[#FF8DC7] shadow-[0_0_12px_rgba(255,30,138,0.35)]',
  },
  {
    idle: 'border-[#FF7A00]/65 bg-[#13052B] text-[#FF9E44] hover:bg-[#FF7A00]/15',
    active: 'border-[#FF7A00] bg-[#FF7A00]/20 text-[#FF9E44] shadow-[0_0_12px_rgba(255,122,0,0.35)]',
  },
] as const;

interface PickCardProps {
  hasWatchlist: boolean;
  queryValid: boolean;
  isGuest?: boolean;
  candidates: MediaItemResponse[];
  candidateCount: number;
  loading: boolean;
  spinning: boolean;
  spinKey: number;
  reelWinner: MediaItemResponse | null;
  picked: MediaItemResponse | null;
  pickedIsSeen: boolean;
  pickedIsInProgress?: boolean;
  spinHistory: SpinHistoryEntry[];
  onPick: () => Promise<void>;
  onSpinComplete: () => void;
  onSelectFromHistory: (item: MediaItemResponse) => void;
  onToggleSeen: (imdbId: string, currentlySeen: boolean) => Promise<void>;
  onToggleProgress?: (mediaId: string, currentlyInProgress: boolean) => Promise<void>;
  onOpenReview?: (item: MediaItemResponse) => void;
}

export function PickCard({
  hasWatchlist,
  queryValid,
  isGuest = false,
  candidates,
  candidateCount,
  loading,
  spinning,
  spinKey,
  reelWinner,
  picked,
  pickedIsSeen,
  pickedIsInProgress = false,
  spinHistory,
  onPick,
  onSpinComplete,
  onSelectFromHistory,
  onToggleSeen,
  onToggleProgress,
  onOpenReview,
}: PickCardProps) {
  const { t, translateGenre, translateMediaType } = useI18n();
  const canPick = hasWatchlist && queryValid && candidateCount > 0;
  const isSeries = picked?.mediaType.toLowerCase().includes('tv');
  const isEpisodic = isEpisodicMediaType(picked?.mediaType);
  const pickedHref = sanitizeExternalUrl(picked?.imdbUrl);

  const buttonLabel = (() => {
    if (loading || spinning) return t('reel.spinning');
    if (!hasWatchlist) return t('reel.pickWatchlistFirst');
    if (!queryValid) return t('reel.fixSyntax');
    if (candidateCount === 0) return t('reel.noMatches');
    return t('reel.spinCta');
  })();

  return (
    <div className="space-y-5">
      <button
        type="button"
        disabled={!canPick || loading || spinning}
        onClick={() => void onPick()}
        className="neo-btn-primary flex w-full items-center justify-center gap-4 px-6 py-4 font-neon text-xl sm:text-[26px] font-normal uppercase tracking-[0.18em] sm:tracking-[0.26em] disabled:cursor-not-allowed"
      >
        <FilmReelIcon className="h-7 w-7 sm:h-8 sm:w-8 shrink-0" spinning={loading || spinning} />
        <span>{buttonLabel}</span>
      </button>

      {spinning && reelWinner && (
        <FilmstripReel
          candidates={candidates}
          winner={reelWinner}
          spinKey={spinKey}
          onSpinComplete={onSpinComplete}
        />
      )}

      {!spinning && picked && (
        <div key={picked.id} className="animate-pop-card ticket-shadow">
          <div className="golden-ticket-frame overflow-hidden">
            <div className="ticket-stub p-5 space-y-4">
            <div className="flex items-center justify-between border-b border-[#FFE600]/30 pb-2 font-mono text-[10px] font-bold uppercase tracking-widest text-[#FFE600]/65">
              <span className="inline-flex items-center gap-1.5 text-[#FFE600]">
                <Ticket className="h-3.5 w-3.5" aria-hidden="true" />
                {t('pick.admitOneNowShowing')}
              </span>
              <span>{t('pick.screenLabel', { id: picked.imdbId ?? picked.id.slice(0, 8).toUpperCase() })}</span>
            </div>

            <div className="flex items-start justify-between gap-3">
              <div className="space-y-1.5">
                <div className="flex flex-wrap items-center gap-1.5">
                  <div className="inline-flex items-center gap-1.5 rounded border border-[#FF1E8A] bg-[#FF1E8A]/20 px-2.5 py-0.5 text-xs font-bold text-[#FF72B6]">
                    {isSeries ? (
                      <Tv className="h-3.5 w-3.5" aria-hidden="true" />
                    ) : (
                      <Film className="h-3.5 w-3.5" aria-hidden="true" />
                    )}
                    <span>{translateMediaType(picked.mediaType)}</span>
                    {picked.releaseYear && <span>• {picked.releaseYear}</span>}
                  </div>
                  {picked.runtimeMinutes !== null && (
                    <span className="inline-flex items-center gap-1 rounded border border-[#00E5FF]/60 bg-[#00E5FF]/15 px-2 py-0.5 text-xs font-bold text-[#00E5FF]">
                      <Clock className="h-3 w-3" aria-hidden="true" />
                      {formatRuntime(picked.runtimeMinutes)}
                    </span>
                  )}
                  {picked.numVotes !== null && (
                    <span className="inline-flex items-center gap-1 rounded border border-purple-400/50 bg-[#1B0938] px-2 py-0.5 text-xs font-semibold text-purple-200">
                      <Users className="h-3 w-3" aria-hidden="true" />
                      {t('pick.votes', { count: formatVotes(picked.numVotes) })}
                    </span>
                  )}
                </div>
                <h3 className="font-display text-2xl font-extrabold text-white">
                  {picked.title}
                </h3>
                {picked.originalTitle &&
                  picked.originalTitle.toLowerCase() !== picked.title.toLowerCase() && (
                    <p className="text-xs italic text-purple-200/70">{picked.originalTitle}</p>
                  )}
                {picked.director && (
                  <p className="text-xs font-semibold text-purple-200/85">
                    {t('pick.directedBy', { director: picked.director })}
                  </p>
                )}
              </div>

              {picked.rating !== null && (
                <div className="flex shrink-0 items-center gap-1 rounded border-2 border-[#FFE600] bg-[#FFE600] px-3 py-1 text-sm font-extrabold text-[#090118] shadow-[3px_3px_0px_rgba(255,230,0,0.35)]">
                  <Star className="h-4 w-4 fill-[#090118]" aria-hidden="true" />
                  <span>{picked.rating}</span>
                </div>
              )}
              {(picked.appRatingCount ?? 0) > 0 &&
                picked.appRating !== null &&
                picked.appRating !== undefined && (
                  <div
                    className="flex shrink-0 items-center gap-1 rounded border border-[#9B6BFF]/70 bg-[#1B0938] px-2.5 py-1 text-xs font-extrabold text-[#E9D5FF]"
                    title={t('review.appScore')}
                  >
                    <Star className="h-3.5 w-3.5 fill-[#9B6BFF] text-[#9B6BFF]" aria-hidden="true" />
                    <span>{picked.appRating.toFixed(2)}</span>
                    <span className="font-normal text-purple-200/70">({picked.appRatingCount})</span>
                  </div>
                )}
            </div>

            {picked.genres.length > 0 && (
              <div className="flex flex-wrap gap-1.5">
                {picked.genres.map((g) => (
                  <span
                    key={g}
                    className="rounded border border-purple-400/50 bg-[#1B0938] px-2.5 py-0.5 text-xs font-semibold text-purple-100"
                  >
                    {translateGenre(g)}
                  </span>
                ))}
              </div>
            )}

            {(pickedHref || !isGuest) && (
              <div className="ticket-perforation pt-4">
                <div className="flex items-end gap-3">
                  {pickedHref && (
                    <a
                      href={pickedHref}
                      target="_blank"
                      rel="noreferrer"
                      onClick={() =>
                        telemetry.trackEvent('title_action', { action: 'imdb_click', surface: 'pick_card' })
                      }
                      className="inline-flex flex-1 items-center justify-center gap-2 rounded border-2 border-purple-400 bg-[#14062B] px-4 py-2.5 text-xs font-extrabold text-purple-100 transition hover:border-[#FFE600] hover:text-[#FFE600]"
                    >
                      <span>{t('pick.openImdb')}</span>
                      <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                    </a>
                  )}
                  {!isGuest && (
                    <div className="flex flex-1 flex-col items-end gap-1.5">
                      {isEpisodic && !pickedIsSeen && onToggleProgress && (
                        <button
                          type="button"
                          aria-pressed={pickedIsInProgress}
                          onClick={() => {
                            telemetry.trackEvent('title_action', {
                              action: pickedIsInProgress ? 'clear_progress' : 'start_progress',
                              surface: 'pick_card',
                            });
                            void onToggleProgress(picked.id, pickedIsInProgress);
                          }}
                          className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0 text-[9px] font-extrabold uppercase tracking-widest leading-[16px] transition ${
                            pickedIsInProgress
                              ? 'border-[#9B6BFF] bg-[#9B6BFF] text-[#090118] shadow-[0_0_8px_rgba(155,107,255,0.5)]'
                              : 'border-[#9B6BFF]/50 bg-[#14062B] text-[#C8B2FF]/80 hover:border-[#9B6BFF] hover:text-[#9B6BFF]'
                          }`}
                        >
                          <Play
                            className={`h-2 w-2 ${pickedIsInProgress ? 'fill-[#090118]' : ''}`}
                            aria-hidden="true"
                          />
                          <span>{pickedIsInProgress ? t('pick.started') : t('pick.start')}</span>
                        </button>
                      )}
                      {pickedIsSeen && onOpenReview && (
                        <button
                          type="button"
                          onClick={() => onOpenReview(picked)}
                          className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0 text-[9px] font-extrabold uppercase tracking-widest leading-[16px] transition ${
                            picked.userRating !== null && picked.userRating !== undefined
                              ? 'border-[#9B6BFF] bg-[#9B6BFF] text-[#090118] shadow-[0_0_8px_rgba(155,107,255,0.5)]'
                              : picked.lastWatchedAt
                                ? 'border-[#9B6BFF] bg-[#9B6BFF]/25 text-[#E9D5FF]'
                                : 'border-[#9B6BFF]/50 bg-[#14062B] text-[#C8B2FF]/80 hover:border-[#9B6BFF] hover:text-[#9B6BFF]'
                          }`}
                        >
                          <Star
                            className={`h-2 w-2 ${
                              picked.userRating !== null && picked.userRating !== undefined
                                ? 'fill-[#090118]'
                                : ''
                            }`}
                            aria-hidden="true"
                          />
                          <span>
                            {picked.userRating !== null && picked.userRating !== undefined
                              ? picked.userRating.toFixed(1)
                              : picked.lastWatchedAt
                                ? t('review.badgeReviewed')
                                : t('review.badgeAdd')}
                          </span>
                        </button>
                      )}
                      <button
                        type="button"
                        aria-pressed={pickedIsSeen}
                        onClick={() => {
                          if (!pickedIsSeen) {
                            telemetry.trackEvent('title_action', { action: 'mark_seen', surface: 'pick_card' });
                          }
                          void onToggleSeen(picked.id, pickedIsSeen);
                        }}
                        className={`inline-flex w-full items-center justify-center gap-2 rounded border-2 px-4 py-2.5 text-xs font-extrabold transition ${
                          pickedIsSeen
                            ? 'border-[#39FF14] bg-[#39FF14] text-[#090118]'
                            : 'border-purple-400 bg-[#14062B] text-purple-100 hover:border-[#39FF14] hover:text-[#39FF14]'
                        }`}
                      >
                        {pickedIsSeen ? (
                          <Check className="h-4 w-4" aria-hidden="true" />
                        ) : (
                          <Eye className="h-4 w-4" aria-hidden="true" />
                        )}
                        <span>{pickedIsSeen ? t('pick.seen') : t('pick.markSeen')}</span>
                      </button>
                    </div>
                  )}
                </div>
              </div>
            )}
          </div>
          </div>
        </div>
      )}

      {spinHistory.length > 0 && (
        <div className="rounded border-2 border-purple-500/50 bg-[#090118]/95 px-3.5 py-2.5 space-y-2 shadow-[0_0_16px_rgba(168,85,247,0.2)]">
          <div className="flex items-center justify-between font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/80">
            <span className="inline-flex items-center gap-1.5">
              <History className="h-3 w-3 text-[#FF5CA8]" aria-hidden="true" />
              <span>{t('pick.marqueeLastSpins')}</span>
            </span>
            <span className="text-[#39FF14]">{t('pick.onBoard', { count: spinHistory.length })}</span>
          </div>
          <div className="flex flex-wrap gap-1.5">
            {spinHistory.map((entry, idx) => {
              const { item, colorIndex } = entry;
              const isCurrent = picked?.id === item.id;
              const slotStyle = MARQUEE_SLOT_STYLES[colorIndex % MARQUEE_SLOT_STYLES.length];
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => onSelectFromHistory(item)}
                  className={`inline-flex max-w-[200px] items-center gap-1.5 rounded border px-2 py-1 text-[11px] font-bold transition ${
                    isCurrent ? slotStyle.active : slotStyle.idle
                  }`}
                >
                  <span className="font-mono text-[10px] opacity-80">
                    {t('pick.slotLabel', { num: String(idx + 1).padStart(2, '0') })}
                  </span>
                  <span className="truncate">{item.title}</span>
                </button>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
