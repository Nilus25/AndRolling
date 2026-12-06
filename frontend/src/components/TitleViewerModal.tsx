import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import {
  Award,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Clock,
  ExternalLink,
  Eye,
  Film,
  Layers,
  ListPlus,
  Minus,
  Play,
  Plus,
  Projector,
  Star,
  Tag,
  Tv,
  Users,
  X,
} from 'lucide-react';
import { isIgnoredStudioName } from '../constants/catalogFilters';
import { prefetchMediaDetails, useMediaDetails } from '../hooks/useMediaDetails';
import { SUPPORTED_WATCH_REGIONS } from '../utils/watchPreferences';
import { useI18n } from '../i18n';
import type { TranslationKey } from '../i18n';
import { telemetry } from '../telemetry';
import type {
  CrewMemberResponse,
  MediaItemResponse,
  StreamingOfferResponse,
  UserSubscription,
  WatchlistResponse,
} from '../types/api';
import {
  formatCountryName,
  formatLanguageName,
  formatRuntime,
  formatVotes,
  isEpisodicMediaType,
  sanitizeExternalUrl,
} from '../utils/formatters';
import {
  buildTmdbImageUrl,
  buildTmdbPersonUrl,
  buildYoutubeWatchUrl,
} from '../utils/tmdb';
import { Modal } from './ui/Modal';

interface TitleViewerModalProps {
  item: MediaItemResponse;
  seen: boolean;
  inProgress: boolean;
  isGuest: boolean;
  watchRegion?: string;
  subscriptions?: UserSubscription[];
  onClose: () => void;
  onToggleSeen: (mediaId: string, currentlySeen: boolean) => Promise<void>;
  onToggleProgress?: (mediaId: string, currentlyInProgress: boolean) => Promise<void>;
  onOpenReview?: (item: MediaItemResponse) => void;
  onSelectTag?: (slug: string) => void;
  onSearchCatalogField?: (query: string) => void;
  ownedWatchlists?: WatchlistResponse[];
  selectedOwnedWatchlist?: WatchlistResponse | null;
  onToggleInActiveWatchlist?: (
    watchlist: WatchlistResponse,
    mediaId: string,
    title: string,
    currentlyInList: boolean,
  ) => Promise<boolean>;
  onSaveWatchlistMembership?: (
    mediaId: string,
    title: string,
    previousIds: string[],
    nextIds: string[],
  ) => Promise<string[] | null>;
  onCreateEmptyWatchlist?: (name: string) => Promise<WatchlistResponse | null>;
  hasPrev?: boolean;
  hasNext?: boolean;
  onPrev?: () => void;
  onNext?: () => void;
  prefetchIds?: string[];
}

const CREW_JOB_KEYS: Record<string, TranslationKey> = {
  CREATOR: 'titleViewer.crewJob.CREATOR',
  DIRECTOR: 'titleViewer.crewJob.DIRECTOR',
  DIRECTOR_OF_PHOTOGRAPHY: 'titleViewer.crewJob.DIRECTOR_OF_PHOTOGRAPHY',
  ORIGINAL_MUSIC_COMPOSER: 'titleViewer.crewJob.ORIGINAL_MUSIC_COMPOSER',
  WRITER: 'titleViewer.crewJob.WRITER',
};

function OfferChip({
  offer,
  subscribed = false,
  tooltip,
}: {
  offer: StreamingOfferResponse;
  subscribed?: boolean;
  tooltip?: string;
}) {
  const logoUrl = buildTmdbImageUrl(offer.logoPath, 'w92');
  return (
    <span
      title={tooltip ?? offer.name}
      className={`inline-flex items-center gap-1.5 rounded border px-2 py-1 text-xs font-semibold ${
        subscribed
          ? 'border-[#00E5FF] bg-[#00E5FF]/15 text-[#00E5FF] shadow-[0_0_8px_rgba(0,229,255,0.25)]'
          : 'border-purple-400/35 bg-[#120426] text-purple-100'
      }`}
    >
      {logoUrl && (
        <img
          src={logoUrl}
          alt={offer.name}
          loading="lazy"
          decoding="async"
          className="h-5 w-5 rounded object-cover"
        />
      )}
      <span>{offer.name}</span>
    </span>
  );
}

const PROJECTOR_STORAGE_KEY = 'androlling_projector_beam';

function readInitialProjectorEnabled(): boolean {
  try {
    const stored = window.localStorage.getItem(PROJECTOR_STORAGE_KEY);
    if (stored === '0') return false;
    if (stored === '1') return true;
  } catch {
    // ignore storage errors
  }
  return typeof window !== 'undefined' ? window.innerWidth >= 640 : true;
}

const CREW_SEARCH_FIELDS: Record<string, string> = {
  CREATOR: 'creator',
  DIRECTOR: 'director',
  DIRECTOR_OF_PHOTOGRAPHY: 'cinematographer',
  ORIGINAL_MUSIC_COMPOSER: 'composer',
  COMPOSER: 'composer',
  WRITER: 'writer',
};

function formatFieldQuery(field: string, rawValue: string): string {
  const trimmed = rawValue.trim();
  if (!trimmed) {
    return '';
  }
  return /\s/.test(trimmed) ? `${field}:"${trimmed}"` : `${field}:${trimmed}`;
}

export function TitleViewerModal({
  item,
  seen,
  inProgress,
  isGuest,
  watchRegion,
  subscriptions = [],
  onClose,
  onToggleSeen,
  onToggleProgress,
  onOpenReview,
  onSelectTag,
  onSearchCatalogField,
  ownedWatchlists = [],
  selectedOwnedWatchlist = null,
  onToggleInActiveWatchlist,
  onSaveWatchlistMembership,
  onCreateEmptyWatchlist,
  hasPrev = false,
  hasNext = false,
  onPrev,
  onNext,
  prefetchIds,
}: TitleViewerModalProps) {
  const { locale, t, translateGenre, translateMediaType } = useI18n();
  const triggerFieldSearch = (field: string, value: string) => {
    const query = formatFieldQuery(field, value);
    if (!query) return;
    onSearchCatalogField?.(query);
    onClose();
  };
  const [activeRegion, setActiveRegion] = useState<string | undefined>(watchRegion);
  const { details, loading, error } = useMediaDetails(item.id, activeRegion);
  const [backdropFailed, setBackdropFailed] = useState(false);
  const [posterFailed, setPosterFailed] = useState(false);
  const [reviewOverride, setReviewOverride] = useState<{
    itemId: string;
    userRating: number | null;
    lastWatchedAt: string | null;
    appRating: number | null;
    appRatingCount: number | null;
  } | null>(null);
  const prevItemReviewRef = useRef({
    id: item.id,
    userRating: item.userRating,
    lastWatchedAt: item.lastWatchedAt,
    appRating: item.appRating,
    appRatingCount: item.appRatingCount,
  });
  const [projectorEnabled, setProjectorEnabled] = useState(readInitialProjectorEnabled);
  const [shuttering, setShuttering] = useState(false);
  const initialMountRef = useRef(true);
  const [panelElement, setPanelElement] = useState<HTMLDivElement | null>(null);
  const scrollContainerRef = useRef<HTMLDivElement | null>(null);
  const [showScrollCue, setShowScrollCue] = useState(false);
  const [containingWatchlistIds, setContainingWatchlistIds] = useState<string[]>([]);
  const [watchlistPickerOpen, setWatchlistPickerOpen] = useState(false);
  const [draftWatchlistIds, setDraftWatchlistIds] = useState<string[]>([]);
  const [newWatchlistName, setNewWatchlistName] = useState('');
  const [savingWatchlists, setSavingWatchlists] = useState(false);
  const [creatingWatchlist, setCreatingWatchlist] = useState(false);
  const [coneGeometry, setConeGeometry] = useState<{
    vw: number;
    vh: number;
    left: number;
    right: number;
    bottom: number;
  }>(() => ({
    vw: typeof window !== 'undefined' ? window.innerWidth : 1200,
    vh: typeof window !== 'undefined' ? window.innerHeight : 800,
    left: typeof window !== 'undefined' ? Math.max(16, (window.innerWidth - 768) / 2) : 216,
    right: typeof window !== 'undefined' ? Math.min(window.innerWidth - 16, (window.innerWidth + 768) / 2) : 984,
    bottom: typeof window !== 'undefined' ? window.innerHeight * 0.72 : 576,
  }));

  const updateScrollCue = useCallback(() => {
    const el = scrollContainerRef.current;
    if (!el) {
      return;
    }
    const scrollable = el.scrollHeight > el.clientHeight + 8;
    const atBottom = el.scrollTop + el.clientHeight >= el.scrollHeight - 8;
    setShowScrollCue(scrollable && !atBottom);
  }, []);

  useLayoutEffect(() => {
    const el = scrollContainerRef.current;
    if (el) {
      el.scrollTop = 0;
    }
    updateScrollCue();
  }, [item.id, details, updateScrollCue]);

  useLayoutEffect(() => {
    if (!panelElement) {
      return;
    }
    const updateGeometry = () => {
      const vw = window.innerWidth || 1200;
      const vh = window.innerHeight || 800;
      const rect = panelElement.getBoundingClientRect();
      if (rect.width > 0 && rect.height > 0) {
        setConeGeometry((prev) =>
          prev.vw === vw &&
          prev.vh === vh &&
          prev.left === rect.left &&
          prev.right === rect.right &&
          prev.bottom === rect.bottom
            ? prev
            : {
                vw,
                vh,
                left: rect.left,
                right: rect.right,
                bottom: rect.bottom,
              },
        );
      }
      updateScrollCue();
    };
    updateGeometry();
    const observer =
      typeof ResizeObserver !== 'undefined' ? new ResizeObserver(updateGeometry) : null;
    observer?.observe(panelElement);
    window.addEventListener('resize', updateGeometry);
    return () => {
      observer?.disconnect();
      window.removeEventListener('resize', updateGeometry);
    };
  }, [panelElement, item.id, details, updateScrollCue]);

  const toggleProjector = () => {
    setProjectorEnabled((prev) => {
      const next = !prev;
      try {
        window.localStorage.setItem(PROJECTOR_STORAGE_KEY, next ? '1' : '0');
      } catch {
        // ignore storage errors
      }
      return next;
    });
  };

  useEffect(() => {
    setBackdropFailed(false);
    setPosterFailed(false);
    setWatchlistPickerOpen(false);
    setNewWatchlistName('');
    setContainingWatchlistIds([]);
    setDraftWatchlistIds([]);
    setReviewOverride(null);
    prevItemReviewRef.current = {
      id: item.id,
      userRating: item.userRating,
      lastWatchedAt: item.lastWatchedAt,
      appRating: item.appRating,
      appRatingCount: item.appRatingCount,
    };
  }, [item.id]);

  useEffect(() => {
    const prev = prevItemReviewRef.current;
    if (prev.id !== item.id) {
      return;
    }
    if (
      prev.userRating !== item.userRating ||
      prev.lastWatchedAt !== item.lastWatchedAt ||
      prev.appRating !== item.appRating ||
      prev.appRatingCount !== item.appRatingCount
    ) {
      prevItemReviewRef.current = {
        id: item.id,
        userRating: item.userRating,
        lastWatchedAt: item.lastWatchedAt,
        appRating: item.appRating,
        appRatingCount: item.appRatingCount,
      };
      setReviewOverride({
        itemId: item.id,
        userRating: item.userRating ?? null,
        lastWatchedAt: item.lastWatchedAt ?? null,
        appRating: item.appRating ?? null,
        appRatingCount: item.appRatingCount ?? null,
      });
    }
  }, [item.id, item.userRating, item.lastWatchedAt, item.appRating, item.appRatingCount]);

  useEffect(() => {
    const serverIds = details?.userState?.containingWatchlistIds;
    if (serverIds) {
      setContainingWatchlistIds(serverIds);
      setDraftWatchlistIds(serverIds);
    }
  }, [details?.userState?.containingWatchlistIds]);

  useEffect(() => {
    if (initialMountRef.current) {
      initialMountRef.current = false;
      return;
    }
    setShuttering(true);
    const timer = window.setTimeout(() => {
      setShuttering(false);
    }, 150);
    return () => window.clearTimeout(timer);
  }, [item.id]);

  useEffect(() => {
    if (!prefetchIds || prefetchIds.length === 0) {
      return;
    }
    for (const id of prefetchIds) {
      void prefetchMediaDetails(id, activeRegion);
    }
  }, [prefetchIds, activeRegion]);

  useEffect(() => {
    if (!onPrev && !onNext) {
      return;
    }
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'ArrowLeft' && hasPrev && onPrev) {
        event.preventDefault();
        onPrev();
      } else if (event.key === 'ArrowRight' && hasNext && onNext) {
        event.preventDefault();
        onNext();
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [hasPrev, hasNext, onPrev, onNext]);

  const titleId = `title-viewer-${item.id}`;
  const activeItem = details?.item ?? item;
  const isEpisodic = isEpisodicMediaType(activeItem.mediaType);
  const isSeries = activeItem.mediaType.toLowerCase().includes('tv');

  const effectiveSeen = details?.userState ? details.userState.seen : seen;
  const effectiveInProgress = details?.userState ? details.userState.inProgress : inProgress;
  const activeReviewOverride = reviewOverride?.itemId === item.id ? reviewOverride : null;
  const effectiveUserRating = activeReviewOverride
    ? activeReviewOverride.userRating
    : details?.userState
      ? details.userState.userRating
      : (item.userRating ?? null);
  const effectiveLastWatchedAt = activeReviewOverride
    ? activeReviewOverride.lastWatchedAt
    : details?.userState
      ? details.userState.lastWatchedAt
      : (item.lastWatchedAt ?? null);
  const hasUserRating = effectiveUserRating !== null && effectiveUserRating !== undefined;
  const isReviewed = hasUserRating || Boolean(effectiveLastWatchedAt);

  const backdropUrl = buildTmdbImageUrl(activeItem.backdropPath, 'w780');
  const posterUrl = buildTmdbImageUrl(activeItem.posterPath, 'w342');
  const imdbHref = sanitizeExternalUrl(activeItem.imdbUrl);
  const trailerHref = buildYoutubeWatchUrl(details?.trailerYoutubeKey);
  const justWatchHref = sanitizeExternalUrl(details?.availability?.justWatchLink);

  const offers = details?.availability?.offers ?? [];
  const streamOffers = offers.filter((o) => o.offerType === 'SUBSCRIPTION');
  const freeOffers = offers.filter(
    (o) => o.offerType === 'FREE' || o.offerType === 'WITH_ADS',
  );
  const rentBuyOffers = offers.filter(
    (o) => o.offerType === 'RENT' || o.offerType === 'BUY',
  );

  const visibleStudios = (details?.studios ?? []).filter((s) => !isIgnoredStudioName(s.name));
  const productionStudios = visibleStudios.filter((s) => s.kind !== 'NETWORK');
  const networkStudios = visibleStudios.filter((s) => s.kind === 'NETWORK');

  const crewByRole = (details?.crew ?? []).reduce<Record<string, CrewMemberResponse[]>>(
    (acc, member) => {
      const list = acc[member.job] ?? [];
      list.push(member);
      acc[member.job] = list;
      return acc;
    },
    {},
  );

  const { vw, vh, left, right, bottom } = coneGeometry;
  const centerX = (left + right) / 2;
  const coneTopY = Math.max(0, bottom - 2);
  const apexHalfWidth = Math.max(20, (right - left) * 0.036);
  const coneClipPolygon = `polygon(${left}px ${coneTopY}px, ${right}px ${coneTopY}px, ${centerX + apexHalfWidth}px ${vh}px, ${centerX - apexHalfWidth}px ${vh}px)`;

  const sideControls = (onPrev || onNext) ? (
    <>
      {onPrev && (
        <button
          type="button"
          disabled={!hasPrev}
          onClick={onPrev}
          aria-label={t('titleViewer.previousTitle')}
          style={{ left: `${Math.max(4, left - 64)}px` }}
          className="fixed top-[42vh] z-30 -translate-y-1/2 p-1.5 text-[#39FF14] transition hover:scale-110 focus:outline-none disabled:cursor-not-allowed disabled:opacity-20"
        >
          <ChevronLeft className="neon-arrow-left h-12 w-12 sm:h-14 sm:w-14" aria-hidden="true" />
        </button>
      )}
      {onNext && (
        <button
          type="button"
          disabled={!hasNext}
          onClick={onNext}
          aria-label={t('titleViewer.nextTitle')}
          style={{ left: `${Math.min(vw - 56, right + 8)}px` }}
          className="fixed top-[42vh] z-30 -translate-y-1/2 p-1.5 text-[#39FF14] transition hover:scale-110 focus:outline-none disabled:cursor-not-allowed disabled:opacity-20"
        >
          <ChevronRight className="neon-arrow-right h-12 w-12 sm:h-14 sm:w-14" aria-hidden="true" />
        </button>
      )}
    </>
  ) : undefined;

  return (
    <Modal
      titleId={titleId}
      onClose={onClose}
      onPanelElement={setPanelElement}
      wrapperClassName="w-full max-w-3xl"
      panelClassName={
        projectorEnabled
          ? 'neo-panel-projector w-full max-w-3xl !max-h-[72vh] !p-0'
          : 'neo-panel-purple w-full max-w-3xl !p-0'
      }
      backdropOverlay={
        projectorEnabled && bottom < vh - 8 ? (
          <div
            aria-hidden="true"
            className={`projector-cone ${loading || shuttering ? 'projector-cone-charging' : ''}`}
          >
            <svg
              viewBox={`0 0 ${vw} ${vh}`}
              preserveAspectRatio="none"
              className="h-full w-full"
            >
              <defs>
                <linearGradient id="projector-outer-cone-h" x1="0%" y1="0%" x2="100%" y2="0%">
                  <stop offset="0%" stopColor="#39FF14" stopOpacity="0" />
                  <stop offset="22%" stopColor="#39FF14" stopOpacity="0.05" />
                  <stop offset="50%" stopColor="#39FF14" stopOpacity="0.11" />
                  <stop offset="78%" stopColor="#39FF14" stopOpacity="0.05" />
                  <stop offset="100%" stopColor="#39FF14" stopOpacity="0" />
                </linearGradient>
                <linearGradient id="projector-core-beam-h" x1="0%" y1="0%" x2="100%" y2="0%">
                  <stop offset="0%" stopColor="#39FF14" stopOpacity="0" />
                  <stop offset="20%" stopColor="#39FF14" stopOpacity="0.07" />
                  <stop offset="50%" stopColor="#39FF14" stopOpacity="0.16" />
                  <stop offset="80%" stopColor="#39FF14" stopOpacity="0.07" />
                  <stop offset="100%" stopColor="#39FF14" stopOpacity="0" />
                </linearGradient>
                <linearGradient id="projector-beam-fade-v" x1="0%" y1="0%" x2="0%" y2="100%">
                  <stop offset="0%" stopColor="white" stopOpacity="0.65" />
                  <stop offset="55%" stopColor="white" stopOpacity="0.78" />
                  <stop offset="100%" stopColor="white" stopOpacity="0.92" />
                </linearGradient>
                <mask id="projector-beam-mask">
                  <rect
                    x="0"
                    y={coneTopY}
                    width={vw}
                    height={Math.max(1, vh - coneTopY)}
                    fill="url(#projector-beam-fade-v)"
                  />
                </mask>
                <clipPath id="projector-exact-cone">
                  <polygon
                    points={`${left},${coneTopY} ${right},${coneTopY} ${centerX + apexHalfWidth},${vh} ${centerX - apexHalfWidth},${vh}`}
                  />
                </clipPath>
                <filter id="projector-cone-blur-soft" x="-20%" y="-5%" width="140%" height="115%">
                  <feGaussianBlur stdDeviation="28 6" />
                </filter>
                <filter id="projector-cone-blur-core" x="-20%" y="-5%" width="140%" height="115%">
                  <feGaussianBlur stdDeviation="16 4" />
                </filter>
              </defs>
              <g clipPath="url(#projector-exact-cone)" mask="url(#projector-beam-mask)">
                <polygon
                  points={`${left},${coneTopY} ${right},${coneTopY} ${centerX + apexHalfWidth},${vh} ${centerX - apexHalfWidth},${vh}`}
                  fill="url(#projector-outer-cone-h)"
                  filter="url(#projector-cone-blur-soft)"
                />
                <polygon
                  points={`${left + (right - left) * 0.14},${coneTopY} ${right - (right - left) * 0.14},${coneTopY} ${centerX + apexHalfWidth * 0.65},${vh} ${centerX - apexHalfWidth * 0.65},${vh}`}
                  fill="url(#projector-core-beam-h)"
                  filter="url(#projector-cone-blur-core)"
                />
              </g>
            </svg>
            <div
              className="projector-grain-layer"
              style={{
                clipPath: coneClipPolygon,
                WebkitMaskImage: `radial-gradient(ellipse 52% 95% at 50% 65%, black 25%, transparent 92%)`,
                maskImage: `radial-gradient(ellipse 52% 95% at 50% 65%, black 25%, transparent 92%)`,
              }}
            />
          </div>
        ) : undefined
      }
      sideControls={sideControls}
    >
      <div className="relative flex min-h-0 flex-col">
        <div
          ref={scrollContainerRef}
          onScroll={updateScrollCue}
          className="scrollbar-none relative overflow-y-auto"
        >
        <div className="relative min-h-[150px] overflow-hidden border-b border-purple-500/35 bg-gradient-to-br from-[#230B47] via-[#13052B] to-[#090118] sm:min-h-[190px]">
          {backdropUrl && !backdropFailed && (
            <img
              src={backdropUrl}
              alt={t('titleViewer.backdropAlt', { title: activeItem.title })}
              loading="eager"
              decoding="async"
              onError={() => setBackdropFailed(true)}
              className="absolute inset-0 h-full w-full object-cover opacity-45"
            />
          )}
          <div
            aria-hidden="true"
            className="absolute inset-0 bg-gradient-to-t from-[#090118] via-[#090118]/70 to-transparent"
          />

          {!isGuest && selectedOwnedWatchlist && onToggleInActiveWatchlist && (() => {
            const inActiveList = containingWatchlistIds.includes(selectedOwnedWatchlist.id);
            const activeLabel = t(
              inActiveList ? 'titleViewer.removeFromActive' : 'titleViewer.addToActive',
              { name: selectedOwnedWatchlist.name },
            );
            return (
              <button
                type="button"
                disabled={savingWatchlists}
                aria-pressed={inActiveList}
                aria-label={activeLabel}
                title={activeLabel}
                onClick={async () => {
                  setSavingWatchlists(true);
                  try {
                    const ok = await onToggleInActiveWatchlist(
                      selectedOwnedWatchlist,
                      activeItem.id,
                      activeItem.title,
                      inActiveList,
                    );
                    if (ok) {
                      setContainingWatchlistIds((prev) =>
                        inActiveList
                          ? prev.filter((id) => id !== selectedOwnedWatchlist.id)
                          : [...prev, selectedOwnedWatchlist.id],
                      );
                    }
                  } finally {
                    setSavingWatchlists(false);
                  }
                }}
                className={`absolute bottom-3 right-3 z-20 flex h-8 w-8 items-center justify-center rounded border transition disabled:opacity-50 ${
                  inActiveList
                    ? 'border-[#FF7A00] bg-[#FF7A00] text-[#090118] shadow-[0_0_12px_rgba(255,122,0,0.45)] hover:bg-[#FF9E44]'
                    : 'border-[#FF7A00]/65 bg-[#090118]/90 text-[#FF9E44] hover:border-[#FF7A00] hover:bg-[#FF7A00]/20'
                }`}
              >
                {inActiveList ? (
                  <Minus className="h-4 w-4" aria-hidden="true" />
                ) : (
                  <Plus className="h-4 w-4" aria-hidden="true" />
                )}
              </button>
            );
          })()}

          <div className="absolute right-3 top-3 z-20 flex items-center gap-1.5">
            <button
              type="button"
              aria-pressed={projectorEnabled}
              onClick={toggleProjector}
              aria-label={
                projectorEnabled
                  ? t('titleViewer.toggleProjectorOff')
                  : t('titleViewer.toggleProjectorOn')
              }
              title={
                projectorEnabled
                  ? t('titleViewer.toggleProjectorOff')
                  : t('titleViewer.toggleProjectorOn')
              }
              className={`rounded border p-1.5 transition ${
                projectorEnabled
                  ? 'border-[#39FF14]/65 bg-[#090118]/90 text-[#39FF14] hover:bg-[#39FF14]/15'
                  : 'border-purple-400/40 bg-[#090118]/90 text-purple-300/70 hover:border-[#39FF14]/50 hover:text-[#39FF14]'
              }`}
            >
              <Projector className="h-4 w-4" aria-hidden="true" />
            </button>
            <button
              type="button"
              onClick={onClose}
              aria-label={t('titleViewer.close')}
              className="rounded border border-[#39FF14]/45 bg-[#090118]/90 p-1.5 text-purple-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54]"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>

          <div className="relative z-10 flex flex-col gap-4 p-5 pt-8 sm:flex-row sm:items-end">
            <div className="aspect-[2/3] w-24 shrink-0 self-center overflow-hidden rounded border-2 border-[#FFE600]/50 bg-[#1B0938] shadow-[0_6px_20px_rgba(0,0,0,0.75)] sm:w-32 sm:self-end">
              {posterUrl && !posterFailed ? (
                <img
                  src={posterUrl}
                  alt={t('pick.posterAlt', { title: activeItem.title })}
                  loading="eager"
                  decoding="async"
                  onError={() => setPosterFailed(true)}
                  className="h-full w-full object-cover"
                />
              ) : (
                <div
                  role="img"
                  aria-label={t('pick.posterUnavailable')}
                  className="flex h-full w-full flex-col items-center justify-center gap-1.5 bg-gradient-to-b from-[#230B47] to-[#120426] p-2 text-center text-[#FFE600]/65"
                >
                  <Film className="h-6 w-6 opacity-80" aria-hidden="true" />
                  <span className="font-mono text-[9px] font-bold uppercase tracking-wider leading-tight text-purple-200/70">
                    {t('pick.posterUnavailable')}
                  </span>
                </div>
              )}
            </div>

            <div className="min-w-0 flex-1 space-y-2 text-center sm:text-left">
              <div className="flex flex-wrap items-center justify-center gap-1.5 sm:justify-start">
                <span
                  title={t('titleViewer.tooltip.formatYear')}
                  className="inline-flex items-center gap-1 rounded border border-[#FF1E8A] bg-[#FF1E8A]/20 px-2 py-0.5 text-xs font-bold text-[#FF72B6]"
                >
                  {isSeries ? (
                    <Tv className="h-3.5 w-3.5" aria-hidden="true" />
                  ) : (
                    <Film className="h-3.5 w-3.5" aria-hidden="true" />
                  )}
                  <span>{translateMediaType(activeItem.mediaType)}</span>
                  {activeItem.releaseYear && <span>• {activeItem.releaseYear}</span>}
                </span>
                {activeItem.runtimeMinutes !== null && (
                  <span
                    title={t('titleViewer.tooltip.runtime')}
                    className="inline-flex items-center gap-1 rounded border border-[#00E5FF]/60 bg-[#00E5FF]/15 px-2 py-0.5 text-xs font-bold text-[#00E5FF]"
                  >
                    <Clock className="h-3 w-3" aria-hidden="true" />
                    {formatRuntime(activeItem.runtimeMinutes)}
                  </span>
                )}
                {activeItem.rated && (
                  <span
                    title={t('titleViewer.tooltip.rated')}
                    className="rounded border border-purple-400/50 bg-[#1B0938] px-2 py-0.5 font-mono text-[11px] font-bold text-purple-100"
                  >
                    {activeItem.rated}
                  </span>
                )}
                {activeItem.originCountry && (() => {
                  const countryName = formatCountryName(activeItem.originCountry, locale);
                  const countryTooltip = countryName
                    ? t('titleViewer.tooltip.originCountryNamed', {
                        country: countryName,
                        code: activeItem.originCountry,
                      })
                    : t('titleViewer.tooltip.originCountry');
                  return (
                    <button
                      type="button"
                      onClick={() => triggerFieldSearch('country', activeItem.originCountry!)}
                      title={countryTooltip}
                      className="rounded border border-purple-400/40 bg-[#1B0938]/80 px-2 py-0.5 font-mono text-[11px] font-semibold text-purple-200 transition hover:border-[#00E5FF] hover:text-[#00E5FF]"
                    >
                      {activeItem.originCountry}
                    </button>
                  );
                })()}
                {activeItem.originalLanguage && (() => {
                  const languageName = formatLanguageName(activeItem.originalLanguage, locale);
                  const languageTooltip = languageName
                    ? t('titleViewer.tooltip.originalLanguageNamed', {
                        language: languageName,
                        code: activeItem.originalLanguage,
                      })
                    : t('titleViewer.tooltip.originalLanguage');
                  return (
                    <button
                      type="button"
                      onClick={() => triggerFieldSearch('lang', activeItem.originalLanguage!)}
                      title={languageTooltip}
                      className="rounded border border-purple-400/40 bg-[#1B0938]/80 px-2 py-0.5 font-mono text-[11px] font-semibold uppercase text-purple-200 transition hover:border-[#00E5FF] hover:text-[#00E5FF]"
                    >
                      {activeItem.originalLanguage}
                    </button>
                  );
                })()}
              </div>

              <h2
                id={titleId}
                className="font-display text-xl font-extrabold leading-tight text-white sm:text-2xl"
              >
                {activeItem.title}
              </h2>

              {activeItem.originalTitle &&
                activeItem.originalTitle.toLowerCase() !== activeItem.title.toLowerCase() && (
                  <p
                    title={t('titleViewer.tooltip.originalTitle')}
                    className="text-xs italic text-purple-200/75"
                  >
                    {activeItem.originalTitle}
                  </p>
                )}

              {details?.tagline && (
                <p
                  title={t('titleViewer.tooltip.tagline')}
                  className="text-xs italic text-[#FFE600]/85"
                >
                  {details.tagline}
                </p>
              )}

              {activeItem.director && (
                <p
                  title={t('titleViewer.tooltip.director')}
                  className="text-xs font-semibold text-purple-200/85"
                >
                  {t('pick.directedBy', { director: activeItem.director })}
                </p>
              )}

              {details?.seriesRun && (
                <div className="flex flex-wrap items-center justify-center gap-1.5 text-[11px] font-semibold text-[#00E5FF] sm:justify-start">
                  {details.seriesRun.seasons !== null && (
                    <span
                      title={t('titleViewer.tooltip.seriesSeasons')}
                      className="rounded border border-[#00E5FF]/40 bg-[#061326] px-2 py-0.5"
                    >
                      {t('titleViewer.seriesSeasons', { count: details.seriesRun.seasons })}
                    </span>
                  )}
                  {details.seriesRun.episodes !== null && (
                    <span
                      title={t('titleViewer.tooltip.seriesEpisodes')}
                      className="rounded border border-[#00E5FF]/40 bg-[#061326] px-2 py-0.5"
                    >
                      {t('titleViewer.seriesEpisodes', { count: details.seriesRun.episodes })}
                    </span>
                  )}
                  {details.seriesRun.status && (
                    <span
                      title={t('titleViewer.tooltip.seriesStatus')}
                      className="rounded border border-purple-400/40 bg-[#1B0938] px-2 py-0.5 text-purple-100"
                    >
                      {details.seriesRun.status}
                    </span>
                  )}
                </div>
              )}

              {details?.franchise && (
                <button
                  type="button"
                  onClick={() => triggerFieldSearch('collection', details.franchise!.name)}
                  title={t('titleViewer.tooltip.franchise')}
                  className="inline-flex items-center gap-1.5 rounded border border-[#FFE600]/45 bg-[#1B0938]/90 px-2.5 py-0.5 text-xs font-bold text-[#FFE600] transition hover:border-[#FFE600] hover:bg-[#FFE600]/15"
                >
                  <Layers className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>
                    {details.franchise.name}
                    {details.franchise.partNumber && details.franchise.totalParts
                      ? ` · ${t('titleViewer.franchisePart', {
                          part: details.franchise.partNumber,
                          total: details.franchise.totalParts,
                        })}`
                      : ''}
                  </span>
                </button>
              )}
            </div>
          </div>
        </div>

        <div className="space-y-4 p-5">
          <div className="flex flex-wrap items-center gap-2.5 border-b border-purple-500/30 pb-4">
            {trailerHref && (
              <a
                href={trailerHref}
                target="_blank"
                rel="noopener noreferrer"
                onClick={() =>
                  telemetry.trackEvent('title_action', {
                    action: 'trailer_click',
                    surface: 'title_viewer',
                  })
                }
                className="inline-flex min-w-[110px] flex-1 items-center justify-center gap-2 rounded border-2 border-[#FF1E8A]/70 bg-[#14062B] px-3.5 py-2 text-xs font-extrabold text-[#FF8DC7] transition hover:border-[#FF1E8A] hover:bg-[#FF1E8A]/15"
              >
                <Play className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('titleViewer.watchTrailer')}</span>
                <ExternalLink className="h-3 w-3" aria-hidden="true" />
              </a>
            )}

            {imdbHref && (
              <a
                href={imdbHref}
                target="_blank"
                rel="noopener noreferrer"
                onClick={() =>
                  telemetry.trackEvent('title_action', {
                    action: 'imdb_click',
                    surface: 'title_viewer',
                  })
                }
                className="inline-flex min-w-[130px] flex-1 items-center justify-center gap-2 rounded border-2 border-purple-400 bg-[#14062B] px-3.5 py-2 text-xs font-extrabold text-purple-100 transition hover:border-[#FFE600] hover:text-[#FFE600]"
              >
                <span>{t('pick.openImdb')}</span>
                <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
              </a>
            )}

            {!isGuest && isEpisodic && !effectiveSeen && onToggleProgress && (
              <button
                type="button"
                aria-pressed={effectiveInProgress}
                onClick={() => {
                  telemetry.trackEvent('title_action', {
                    action: effectiveInProgress ? 'clear_progress' : 'start_progress',
                    surface: 'title_viewer',
                  });
                  void onToggleProgress(activeItem.id, effectiveInProgress);
                }}
                className={`inline-flex min-w-[120px] flex-1 items-center justify-center gap-2 rounded border-2 px-3.5 py-2 text-xs font-extrabold transition ${
                  effectiveInProgress
                    ? 'border-[#9B6BFF] bg-[#9B6BFF] text-[#090118] shadow-[0_0_12px_rgba(155,107,255,0.45)]'
                    : 'border-[#9B6BFF]/60 bg-[#14062B] text-[#C8B2FF] hover:border-[#9B6BFF] hover:text-white'
                }`}
              >
                <Play
                  className={`h-3.5 w-3.5 ${effectiveInProgress ? 'fill-[#090118]' : ''}`}
                  aria-hidden="true"
                />
                <span>{effectiveInProgress ? t('pick.started') : t('pick.start')}</span>
              </button>
            )}

            {!isGuest && effectiveSeen && onOpenReview && (
              <button
                type="button"
                onClick={() =>
                  onOpenReview({
                    ...activeItem,
                    userRating: effectiveUserRating,
                    lastWatchedAt: effectiveLastWatchedAt,
                  })
                }
                className={`inline-flex min-w-[120px] flex-1 items-center justify-center gap-2 rounded border-2 px-3.5 py-2 text-xs font-extrabold transition ${
                  isReviewed
                    ? 'border-[#9B6BFF] bg-[#9B6BFF] text-[#090118] shadow-[0_0_12px_rgba(155,107,255,0.45)]'
                    : 'border-[#9B6BFF]/60 bg-[#14062B] text-[#C8B2FF] hover:border-[#9B6BFF] hover:text-white'
                }`}
              >
                <Star
                  className={`h-3.5 w-3.5 ${isReviewed ? 'fill-[#090118]' : ''}`}
                  aria-hidden="true"
                />
                <span>
                  {hasUserRating
                    ? effectiveUserRating.toFixed(1)
                    : isReviewed
                      ? t('review.badgeReviewed')
                      : t('review.badgeAdd')}
                </span>
              </button>
            )}

            {!isGuest && (
              <button
                type="button"
                aria-pressed={effectiveSeen}
                onClick={() => {
                  if (!effectiveSeen) {
                    telemetry.trackEvent('title_action', {
                      action: 'mark_seen',
                      surface: 'title_viewer',
                    });
                  }
                  void onToggleSeen(activeItem.id, effectiveSeen);
                }}
                className={`inline-flex min-w-[130px] flex-1 items-center justify-center gap-2 rounded border-2 px-3.5 py-2 text-xs font-extrabold transition ${
                  effectiveSeen
                    ? 'border-[#39FF14] bg-[#39FF14] text-[#090118]'
                    : 'border-purple-400 bg-[#14062B] text-purple-100 hover:border-[#39FF14] hover:text-[#39FF14]'
                }`}
              >
                {effectiveSeen ? (
                  <Check className="h-4 w-4" aria-hidden="true" />
                ) : (
                  <Eye className="h-4 w-4" aria-hidden="true" />
                )}
                <span>{effectiveSeen ? t('pick.seen') : t('pick.markSeen')}</span>
              </button>
            )}

            {!isGuest && onSaveWatchlistMembership && (
              <button
                type="button"
                aria-expanded={watchlistPickerOpen}
                onClick={() => {
                  setDraftWatchlistIds(containingWatchlistIds);
                  setWatchlistPickerOpen((prev) => !prev);
                }}
                className="inline-flex min-w-[140px] flex-1 items-center justify-center gap-2 rounded border-2 border-[#00E5FF]/65 bg-[#061326] px-3.5 py-2 text-xs font-extrabold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF] hover:text-[#061326]"
              >
                <ListPlus className="h-4 w-4" aria-hidden="true" />
                <span>{t('titleViewer.manageWatchlists')}</span>
              </button>
            )}

            {isGuest && (
              <p className="w-full text-center text-xs text-purple-200/75">
                {t('titleViewer.guestBuildCta')}
              </p>
            )}
          </div>

          {!isGuest && watchlistPickerOpen && onSaveWatchlistMembership && (
            <div className="rounded-lg border-2 border-[#00E5FF]/55 bg-[#061326]/95 p-3 space-y-2.5">
              <div className="flex items-center justify-between">
                <h3 className="text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
                  {t('titleViewer.watchlistPickerTitle')}
                </h3>
                <button
                  type="button"
                  onClick={() => setWatchlistPickerOpen(false)}
                  aria-label="Close watchlist picker"
                  className="text-purple-200/70 hover:text-white"
                >
                  <X className="h-4 w-4" aria-hidden="true" />
                </button>
              </div>

              {ownedWatchlists.length === 0 ? (
                <p className="text-xs text-purple-200/75">{t('titleViewer.noOwnedWatchlists')}</p>
              ) : (
                <div className="max-h-40 space-y-1 overflow-y-auto pr-1">
                  {ownedWatchlists.map((wl) => {
                    const checked = draftWatchlistIds.includes(wl.id);
                    return (
                      <label
                        key={wl.id}
                        className="flex cursor-pointer items-center justify-between gap-2 rounded border border-purple-500/25 bg-[#090118] px-2.5 py-1.5 text-xs text-white hover:border-[#00E5FF]/60"
                      >
                        <span className="flex items-center gap-2 min-w-0">
                          <input
                            type="checkbox"
                            checked={checked}
                            onChange={() =>
                              setDraftWatchlistIds((prev) =>
                                prev.includes(wl.id)
                                  ? prev.filter((id) => id !== wl.id)
                                  : [...prev, wl.id],
                              )
                            }
                            className="h-3.5 w-3.5 accent-[#00E5FF]"
                          />
                          <span className="truncate font-semibold">{wl.name}</span>
                        </span>
                        <span className="shrink-0 text-[10px] text-purple-200/65">
                          {wl.itemCount}
                        </span>
                      </label>
                    );
                  })}
                </div>
              )}

              {onCreateEmptyWatchlist && (
                <div className="flex items-center gap-2">
                  <input
                    type="text"
                    value={newWatchlistName}
                    onChange={(e) => setNewWatchlistName(e.target.value)}
                    placeholder={t('titleViewer.newWatchlistPlaceholder')}
                    aria-label={t('titleViewer.newWatchlistPlaceholder')}
                    className="flex-1 rounded border border-[#00E5FF]/40 bg-[#090118] px-2.5 py-1 text-xs text-white placeholder:text-purple-300/40 focus:border-[#00E5FF] focus:outline-none"
                  />
                  <button
                    type="button"
                    disabled={creatingWatchlist || !newWatchlistName.trim()}
                    onClick={async () => {
                      if (!newWatchlistName.trim()) return;
                      setCreatingWatchlist(true);
                      try {
                        const created = await onCreateEmptyWatchlist(newWatchlistName.trim());
                        if (created) {
                          setDraftWatchlistIds((prev) =>
                            prev.includes(created.id) ? prev : [...prev, created.id],
                          );
                          setNewWatchlistName('');
                        }
                      } finally {
                        setCreatingWatchlist(false);
                      }
                    }}
                    className="rounded border border-[#00E5FF] bg-[#00E5FF]/15 px-2.5 py-1 text-xs font-bold text-[#00E5FF] hover:bg-[#00E5FF] hover:text-[#061326] disabled:opacity-40"
                  >
                    {t('titleViewer.createWatchlist')}
                  </button>
                </div>
              )}

              <div className="flex justify-end">
                <button
                  type="button"
                  disabled={savingWatchlists}
                  onClick={async () => {
                    setSavingWatchlists(true);
                    try {
                      const updated = await onSaveWatchlistMembership(
                        activeItem.id,
                        activeItem.title,
                        containingWatchlistIds,
                        draftWatchlistIds,
                      );
                      if (updated) {
                        setContainingWatchlistIds(updated);
                        setWatchlistPickerOpen(false);
                      }
                    } finally {
                      setSavingWatchlists(false);
                    }
                  }}
                  className="rounded border-2 border-[#39FF14] bg-[#39FF14] px-3.5 py-1 text-xs font-extrabold text-[#090118] hover:brightness-110 disabled:opacity-40"
                >
                  {t('titleViewer.saveWatchlists')}
                </button>
              </div>
            </div>
          )}

          {activeItem.genres.length > 0 && (
            <div className="flex flex-wrap gap-1.5">
              {activeItem.genres.map((g) => (
                <button
                  key={g}
                  type="button"
                  onClick={() => triggerFieldSearch('genre', g)}
                  title={t('titleViewer.tooltip.genre')}
                  className="rounded border border-purple-400/45 bg-[#1B0938] px-2.5 py-0.5 text-xs font-semibold text-purple-100 transition hover:border-[#00E5FF] hover:text-[#00E5FF]"
                >
                  {translateGenre(g)}
                </button>
              ))}
            </div>
          )}

          {(activeItem.imdbRating !== null ||
            activeItem.tmdbRating !== null ||
            activeItem.rtCriticScore !== null ||
            activeItem.metacriticScore !== null ||
            (activeItem.appRatingCount ?? 0) > 0) && (
            <section className="space-y-1.5">
              <h3 className="font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/75">
                {t('titleViewer.scoresHeading')}
              </h3>
              <div className="flex flex-wrap gap-2">
                {activeItem.imdbRating !== null && activeItem.imdbRating !== undefined && (
                  <span
                    title={t('titleViewer.tooltip.imdbRating')}
                    className="inline-flex items-center gap-1.5 rounded border border-[#FFE600]/65 bg-[#FFE600]/15 px-2.5 py-1 text-xs font-extrabold text-[#FFE600]"
                  >
                    <Star className="h-3.5 w-3.5 fill-[#FFE600]" aria-hidden="true" />
                    <span>IMDb {activeItem.imdbRating.toFixed(1)}</span>
                    {activeItem.imdbVotes ? (
                      <span className="font-normal text-[#FFE600]/80">
                        ({formatVotes(activeItem.imdbVotes)})
                      </span>
                    ) : null}
                  </span>
                )}
                {activeItem.tmdbRating !== null && activeItem.tmdbRating !== undefined && (
                  <span
                    title={t('titleViewer.tooltip.tmdbRating')}
                    className="inline-flex items-center gap-1.5 rounded border border-[#00E5FF]/55 bg-[#00E5FF]/10 px-2.5 py-1 text-xs font-extrabold text-[#00E5FF]"
                  >
                    <span>TMDB {activeItem.tmdbRating.toFixed(1)}</span>
                    {activeItem.tmdbVotes ? (
                      <span className="font-normal text-[#00E5FF]/80">
                        ({formatVotes(activeItem.tmdbVotes)})
                      </span>
                    ) : null}
                  </span>
                )}
                {activeItem.rtCriticScore !== null && activeItem.rtCriticScore !== undefined && (
                  <span
                    title={t('titleViewer.tooltip.rtRating')}
                    className="inline-flex items-center gap-1 rounded border border-purple-400/50 bg-[#1B0938] px-2.5 py-1 text-xs font-bold text-purple-100"
                  >
                    <span>RT {activeItem.rtCriticScore}%</span>
                  </span>
                )}
                {activeItem.metacriticScore !== null && activeItem.metacriticScore !== undefined && (
                  <span
                    title={t('titleViewer.tooltip.mcRating')}
                    className="inline-flex items-center gap-1 rounded border border-purple-400/50 bg-[#1B0938] px-2.5 py-1 text-xs font-bold text-purple-100"
                  >
                    <span>MC {activeItem.metacriticScore}</span>
                  </span>
                )}
                {(activeItem.appRatingCount ?? 0) > 0 &&
                  activeItem.appRating !== null &&
                  activeItem.appRating !== undefined && (
                    <span
                      title={t('titleViewer.tooltip.appRating')}
                      className="inline-flex items-center gap-1.5 rounded border border-[#39FF14]/55 bg-[#39FF14]/15 px-2.5 py-1 text-xs font-extrabold text-[#39FF14]"
                    >
                      <span>AndRolling {activeItem.appRating.toFixed(2)}</span>
                      <span className="font-normal text-[#39FF14]/80">
                        ({activeItem.appRatingCount})
                      </span>
                    </span>
                  )}
              </div>
            </section>
          )}

          {activeItem.overview && (
            <section className="space-y-1">
              <h3 className="font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/75">
                {t('titleViewer.synopsisHeading')}
              </h3>
              <p className="text-sm leading-relaxed text-purple-100/90">
                {activeItem.overview}
              </p>
            </section>
          )}

          {details?.awardsText && (
            <section
              title={t('titleViewer.tooltip.awards')}
              className="flex items-start gap-2 rounded border border-[#FFE600]/35 bg-[#1B0938]/75 px-3 py-2 text-xs text-[#FFE600]/90"
            >
              <Award className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <div>
                <span className="font-bold">{t('titleViewer.awardsHeading')}: </span>
                <span className="text-purple-100/90">{details.awardsText}</span>
              </div>
            </section>
          )}

          {details && (() => {
            const effectiveAvailabilityRegion =
              activeRegion ?? details.availability?.region ?? 'ES';
            const subscribedIdsInRegion = new Set(
              subscriptions
                .filter((s) => s.regionCode === effectiveAvailabilityRegion)
                .map((s) => s.providerId),
            );
            const subscriptionRegions = Array.from(
              new Set(subscriptions.map((s) => s.regionCode)),
            );
            return (
              <section className="space-y-2 rounded border border-purple-500/35 bg-[#0D0620]/90 p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="font-mono text-[10px] font-bold uppercase tracking-widest text-purple-200/85">
                      {t('titleViewer.whereToWatch')} ·{' '}
                      {t('titleViewer.justWatchRegion', { region: effectiveAvailabilityRegion })}
                    </h3>
                    <select
                      aria-label={t('account.watchRegionLabel')}
                      title={t('titleViewer.tooltip.watchRegion')}
                      value={effectiveAvailabilityRegion}
                      onChange={(e) => setActiveRegion(e.target.value)}
                      className="rounded border border-purple-500/45 bg-[#14062B] px-1.5 py-0.5 font-mono text-[10px] font-bold text-[#00E5FF] focus:border-[#00E5FF] focus:outline-none"
                    >
                      {SUPPORTED_WATCH_REGIONS.map((code) => (
                        <option key={code} value={code}>
                          {code}
                        </option>
                      ))}
                    </select>
                    {subscriptionRegions.length > 1 &&
                      subscriptionRegions.map((code) => (
                        <button
                          key={code}
                          type="button"
                          title={t('titleViewer.tooltip.watchRegion')}
                          onClick={() => setActiveRegion(code)}
                          className={`rounded px-1.5 py-0.5 font-mono text-[10px] font-bold transition ${
                            code === effectiveAvailabilityRegion
                              ? 'bg-[#00E5FF] text-[#090118]'
                              : 'border border-[#00E5FF]/45 bg-[#14062B] text-[#00E5FF] hover:border-[#00E5FF]'
                          }`}
                        >
                          {code}
                        </button>
                      ))}
                  </div>
                  {justWatchHref && (
                    <a
                      href={justWatchHref}
                      target="_blank"
                      rel="noopener noreferrer"
                      title={t('titleViewer.tooltip.justWatch')}
                      onClick={() =>
                        telemetry.trackEvent('title_action', {
                          action: 'justwatch_click',
                          surface: 'title_viewer',
                        })
                      }
                      className="inline-flex items-center gap-1 text-[11px] font-semibold text-purple-300/80 underline decoration-purple-400/50 underline-offset-2 transition hover:text-[#FFE600]"
                    >
                      <span>{t('titleViewer.justWatchAttribution')}</span>
                      <ExternalLink className="h-3 w-3" aria-hidden="true" />
                    </a>
                  )}
                </div>

                {offers.length === 0 ? (
                  <p className="text-xs text-purple-200/70">
                    {t('titleViewer.noOffersInRegion', { region: effectiveAvailabilityRegion })}
                  </p>
                ) : (
                  <>
                    {streamOffers.length > 0 && (
                      <div className="space-y-1">
                        <div className="text-[11px] font-semibold text-purple-300/75">
                          {t('titleViewer.streamingSubscription')}
                        </div>
                        <div className="flex flex-wrap gap-1.5">
                          {streamOffers.map((offer) => {
                            const isSubscribed = subscribedIdsInRegion.has(offer.tmdbProviderId);
                            return (
                              <OfferChip
                                key={`sub-${offer.tmdbProviderId}`}
                                offer={offer}
                                subscribed={isSubscribed}
                                tooltip={t(
                                  isSubscribed
                                    ? 'titleViewer.tooltip.offerSubscribed'
                                    : 'titleViewer.tooltip.offerStream',
                                  { provider: offer.name },
                                )}
                              />
                            );
                          })}
                        </div>
                      </div>
                    )}

                    {freeOffers.length > 0 && (
                      <div className="space-y-1">
                        <div className="text-[11px] font-semibold text-purple-300/75">
                          {t('titleViewer.streamingFree')}
                        </div>
                        <div className="flex flex-wrap gap-1.5">
                          {freeOffers.map((offer) => {
                            const isSubscribed = subscribedIdsInRegion.has(offer.tmdbProviderId);
                            return (
                              <OfferChip
                                key={`free-${offer.tmdbProviderId}`}
                                offer={offer}
                                subscribed={isSubscribed}
                                tooltip={t(
                                  isSubscribed
                                    ? 'titleViewer.tooltip.offerSubscribed'
                                    : 'titleViewer.tooltip.offerFree',
                                  { provider: offer.name },
                                )}
                              />
                            );
                          })}
                        </div>
                      </div>
                    )}

                    {rentBuyOffers.length > 0 && (
                      <div className="space-y-1">
                        <div className="text-[11px] font-semibold text-purple-300/75">
                          {t('titleViewer.streamingRentBuy')}
                        </div>
                        <div className="flex flex-wrap gap-1.5">
                          {rentBuyOffers.map((offer) => {
                            const isSubscribed = subscribedIdsInRegion.has(offer.tmdbProviderId);
                            return (
                              <OfferChip
                                key={`rb-${offer.offerType}-${offer.tmdbProviderId}`}
                                offer={offer}
                                subscribed={isSubscribed}
                                tooltip={t(
                                  isSubscribed
                                    ? 'titleViewer.tooltip.offerSubscribed'
                                    : 'titleViewer.tooltip.offerRentBuy',
                                  { provider: offer.name },
                                )}
                              />
                            );
                          })}
                        </div>
                      </div>
                    )}
                  </>
                )}
              </section>
            );
          })()}

          {details && details.cast.length > 0 && (
            <section className="space-y-1.5">
              <h3 className="inline-flex items-center gap-1.5 font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/75">
                <Users className="h-3 w-3" aria-hidden="true" />
                <span>{t('titleViewer.castHeading')}</span>
              </h3>
              <div className="flex flex-wrap gap-1.5">
                {details.cast.map((member) => {
                  const personUrl = buildTmdbPersonUrl(member.tmdbPersonId);
                  const profileUrl = buildTmdbImageUrl(member.profilePath, 'w45');
                  return (
                    <div
                      key={member.tmdbPersonId}
                      className="inline-flex items-center rounded border border-purple-400/40 bg-[#1B0938] text-xs font-semibold text-purple-100 transition hover:border-[#00E5FF]"
                    >
                      <button
                        type="button"
                        onClick={() => triggerFieldSearch('actor', member.name)}
                        title={t('titleViewer.tooltip.castMemberStatic')}
                        className="inline-flex items-center gap-1.5 px-2.5 py-1 transition hover:text-[#00E5FF]"
                      >
                        {profileUrl && (
                          <img
                            src={profileUrl}
                            alt=""
                            loading="lazy"
                            decoding="async"
                            className="h-5 w-5 rounded-full object-cover"
                          />
                        )}
                        <span>{member.name}</span>
                      </button>
                      {personUrl && (
                        <a
                          href={personUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          onClick={(e) => e.stopPropagation()}
                          title={t('titleViewer.tooltip.castMember')}
                          aria-label={`${member.name} TMDB`}
                          className="border-l border-purple-400/25 px-1.5 py-1 text-purple-300/75 transition hover:text-[#00E5FF]"
                        >
                          <ExternalLink className="h-3 w-3" aria-hidden="true" />
                        </a>
                      )}
                    </div>
                  );
                })}
              </div>
            </section>
          )}

          {details && details.crew.length > 0 && (
            <section className="space-y-1.5">
              <h3 className="font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/75">
                {t('titleViewer.crewHeading')}
              </h3>
              <div className="grid gap-2 sm:grid-cols-2">
                {Object.entries(crewByRole).map(([job, members]) => {
                  const jobKey = CREW_JOB_KEYS[job];
                  const jobLabel = jobKey ? t(jobKey) : job;
                  return (
                    <div
                      key={job}
                      className="rounded border border-purple-500/25 bg-[#120426] px-2.5 py-2 text-xs"
                    >
                      <div
                        title={t('titleViewer.tooltip.crewRole')}
                        className="font-mono text-[10px] font-bold uppercase tracking-wider text-purple-300/75"
                      >
                        {jobLabel}
                      </div>
                      <div className="mt-1 flex flex-wrap gap-x-2.5 gap-y-1">
                        {members.map((member) => {
                          const personUrl = buildTmdbPersonUrl(member.tmdbPersonId);
                          const crewField = CREW_SEARCH_FIELDS[job] ?? 'person';
                          return (
                            <span
                              key={`${job}-${member.tmdbPersonId}`}
                              className="inline-flex items-center gap-1"
                            >
                              <button
                                type="button"
                                onClick={() => triggerFieldSearch(crewField, member.name)}
                                title={t('titleViewer.tooltip.crewMemberStatic')}
                                className="font-semibold text-purple-100 underline decoration-purple-400/40 underline-offset-2 transition hover:text-[#00E5FF]"
                              >
                                {member.name}
                              </button>
                              {personUrl && (
                                <a
                                  href={personUrl}
                                  target="_blank"
                                  rel="noopener noreferrer"
                                  onClick={(e) => e.stopPropagation()}
                                  title={t('titleViewer.tooltip.crewMember')}
                                  aria-label={`${member.name} TMDB`}
                                  className="text-purple-300/70 transition hover:text-[#00E5FF]"
                                >
                                  <ExternalLink className="h-3 w-3" aria-hidden="true" />
                                </a>
                              )}
                            </span>
                          );
                        })}
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>
          )}

          {(productionStudios.length > 0 || networkStudios.length > 0) && (
            <section className="flex flex-wrap gap-4 text-xs text-purple-200/80">
              {productionStudios.length > 0 && (
                <div className="space-y-1">
                  <div className="font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/70">
                    {t('titleViewer.studiosHeading')}
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {productionStudios.map((studio) => (
                      <button
                        key={studio.tmdbCompanyId}
                        type="button"
                        onClick={() => triggerFieldSearch('studio', studio.name)}
                        title={t('titleViewer.tooltip.studio')}
                        className="rounded border border-purple-400/30 bg-[#120426] px-2 py-0.5 text-[11px] transition hover:border-[#00E5FF] hover:text-[#00E5FF]"
                      >
                        {studio.name}
                      </button>
                    ))}
                  </div>
                </div>
              )}
              {networkStudios.length > 0 && (
                <div className="space-y-1">
                  <div className="font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/70">
                    {t('titleViewer.networksHeading')}
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {networkStudios.map((network) => (
                      <button
                        key={network.tmdbCompanyId}
                        type="button"
                        onClick={() => triggerFieldSearch('studio', network.name)}
                        title={t('titleViewer.tooltip.network')}
                        className="rounded border border-purple-400/30 bg-[#120426] px-2 py-0.5 text-[11px] transition hover:border-[#00E5FF] hover:text-[#00E5FF]"
                      >
                        {network.name}
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </section>
          )}

          {details?.tags && details.tags.length > 0 && (
            <section className="space-y-1.5">
              <h3 className="inline-flex items-center gap-1.5 font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/75">
                <Tag className="h-3 w-3" aria-hidden="true" />
                <span>{t('titleViewer.tagsHeading')}</span>
              </h3>
              <div className="flex max-h-28 flex-wrap gap-1.5 overflow-y-auto pr-1">
                {details.tags.map((tag) => (
                  <button
                    key={tag.slug}
                    type="button"
                    title={t('titleViewer.tooltip.tag', { slug: tag.slug })}
                    onClick={() => {
                      if (onSearchCatalogField) {
                        triggerFieldSearch('tag', tag.slug);
                      } else {
                        onSelectTag?.(tag.slug);
                        onClose();
                      }
                    }}
                    className="rounded border border-purple-400/35 bg-[#1B0938] px-2.5 py-1 text-[11px] font-semibold text-purple-100 transition hover:border-[#00E5FF] hover:text-[#00E5FF]"
                  >
                    {tag.label.replace(/\b\p{L}/gu, (c) => c.toUpperCase())}
                  </button>
                ))}
              </div>
            </section>
          )}

          {!loading && error && (
            <p className="text-xs text-purple-300/75">{t('titleViewer.detailsUnavailable')}</p>
          )}
        </div>
        </div>
        {showScrollCue && (
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-x-0 bottom-0 z-20 flex h-9 items-end justify-center bg-gradient-to-t from-[#090118] via-[#090118]/85 to-transparent pb-1.5"
          >
            <ChevronDown className="h-4 w-4 animate-bounce text-[#9B6BFF]" />
          </div>
        )}
      </div>
    </Modal>
  );
}
