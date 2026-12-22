import { memo, useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { ChevronDown, ChevronUp, Plus, Tag, X } from 'lucide-react';
import type { ApiClient } from '../api/client';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { updateCachedMediaTags } from '../hooks/useMediaDetails';
import { useI18n } from '../i18n';
import type { CommunityTagOptionResponse, TitleTagResponse } from '../types/api';
import { EMPTY_TITLE_TAGS } from '../utils/constants';
import { getErrorMessage } from '../utils/errors';

interface TitleTagsSectionProps {
  mediaId: string;
  tags: TitleTagResponse[];
  isGuest: boolean;
  onBrowseTag: (slug: string) => void;
  apiClient: ApiClient;
}

function formatTagLabel(label: string): string {
  return label.replace(/\b\p{L}/gu, (c) => c.toUpperCase());
}

function normalizeCandidateSlug(raw: string): string {
  return raw
    .normalize('NFD')
    .replace(/\p{M}+/gu, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
}

interface TagChipProps {
  tag: TitleTagResponse;
  isGuest: boolean;
  busy: boolean;
  onBrowseTag: (slug: string) => void;
  onVote: (slug: string, targetVote: -1 | 0 | 1) => void;
}

const TagChip = memo(function TagChip({
  tag,
  isGuest,
  busy,
  onBrowseTag,
  onVote,
}: TagChipProps) {
  const { t } = useI18n();
  const displayLabel = formatTagLabel(tag.label);
  const userVote = tag.userVote ?? 0;
  const isUpvoted = userVote === 1;
  const isDownvoted = userVote === -1;
  const isCommunity = tag.source === 'USER';
  const showScore = tag.voteScore !== 0 || userVote !== 0;

  const containerTone = tag.hidden
    ? 'border-[#FF2E54]/40 bg-[#1B0938]/55 opacity-75'
    : isUpvoted
      ? 'border-[#39FF14]/65 bg-[#1B0938]'
      : isDownvoted
        ? 'border-[#FF2E54]/55 bg-[#1B0938]'
        : isCommunity
          ? 'border-[#00E5FF]/40 bg-[#1B0938]'
          : 'border-purple-400/35 bg-[#1B0938]';

  const scoreTone = isUpvoted
    ? 'text-[#39FF14]'
    : isDownvoted || tag.voteScore < 0
      ? 'text-[#FF2E54]'
      : 'text-purple-200/80';

  return (
    <div
      data-testid={`title-tag-chip-${tag.slug}`}
      className={`inline-flex items-center rounded border text-[11px] font-semibold transition ${containerTone}`}
    >
      <button
        type="button"
        title={
          isCommunity
            ? `${t('titleViewer.tagsCommunityBadge')} · ${t('titleViewer.tooltip.tag', { slug: tag.slug })}`
            : t('titleViewer.tooltip.tag', { slug: tag.slug })
        }
        onClick={() => onBrowseTag(tag.slug)}
        className="px-2.5 py-1 text-purple-100 transition hover:text-[#00E5FF]"
      >
        {displayLabel}
      </button>

      {isGuest ? (
        tag.voteScore > 0 ? (
          <span className="border-l border-purple-400/20 px-1.5 py-1 font-mono text-[10px] text-purple-200/80">
            +{tag.voteScore}
          </span>
        ) : null
      ) : (
        <div className="inline-flex items-center border-l border-purple-400/25">
          <button
            type="button"
            disabled={busy}
            aria-pressed={isUpvoted}
            aria-label={t(isUpvoted ? 'titleViewer.tagsRemoveUpvote' : 'titleViewer.tagsUpvote', {
              label: displayLabel,
            })}
            title={t(isUpvoted ? 'titleViewer.tagsRemoveUpvote' : 'titleViewer.tagsUpvote', {
              label: displayLabel,
            })}
            onClick={() => onVote(tag.slug, isUpvoted ? 0 : 1)}
            className={`inline-flex items-center justify-center px-1.5 py-1 transition disabled:opacity-50 ${
              isUpvoted ? 'text-[#39FF14]' : 'text-purple-300/75 hover:text-[#39FF14]'
            }`}
          >
            <ChevronUp className="h-3.5 w-3.5" aria-hidden="true" />
          </button>

          {showScore && (
            <span
              data-testid={`title-tag-score-${tag.slug}`}
              className={`min-w-[1.25rem] text-center font-mono text-[10px] font-bold ${scoreTone}`}
            >
              {tag.voteScore > 0 ? `+${tag.voteScore}` : tag.voteScore}
            </span>
          )}

          <button
            type="button"
            disabled={busy}
            aria-pressed={isDownvoted}
            aria-label={t(isDownvoted ? 'titleViewer.tagsRemoveDownvote' : 'titleViewer.tagsDownvote', {
              label: displayLabel,
            })}
            title={t(isDownvoted ? 'titleViewer.tagsRemoveDownvote' : 'titleViewer.tagsDownvote', {
              label: displayLabel,
            })}
            onClick={() => onVote(tag.slug, isDownvoted ? 0 : -1)}
            className={`inline-flex items-center justify-center px-1.5 py-1 transition disabled:opacity-50 ${
              isDownvoted ? 'text-[#FF2E54]' : 'text-purple-300/65 hover:text-[#FF2E54]'
            }`}
          >
            <ChevronDown className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        </div>
      )}
    </div>
  );
});

export const TitleTagsSection = memo(function TitleTagsSection({
  mediaId,
  tags,
  isGuest,
  onBrowseTag,
  apiClient,
}: TitleTagsSectionProps) {
  const { t } = useI18n();
  const [prevMediaId, setPrevMediaId] = useState(mediaId);
  const [overrideTags, setOverrideTags] = useState<{
    mediaId: string;
    tags: TitleTagResponse[];
  } | null>(null);
  const [busySlugs, setBusySlugs] = useState<Set<string>>(() => new Set());
  const [addOpen, setAddOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [suggestions, setSuggestions] = useState<CommunityTagOptionResponse[]>([]);
  const [submittingAdd, setSubmittingAdd] = useState(false);
  const [showHidden, setShowHidden] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const debouncedQuery = useDebouncedValue(query, 200);

  if (mediaId !== prevMediaId) {
    setPrevMediaId(mediaId);
    setOverrideTags(null);
    setBusySlugs(new Set());
    setAddOpen(false);
    setQuery('');
    setSuggestions([]);
    setShowHidden(false);
    setErrorMessage(null);
  }

  const effectiveTags =
    overrideTags?.mediaId === mediaId ? overrideTags.tags : (tags ?? EMPTY_TITLE_TAGS);

  const { visibleTags, hiddenTags, attachedSlugs } = useMemo(() => {
    const visible: TitleTagResponse[] = [];
    const hidden: TitleTagResponse[] = [];
    const slugs = new Set<string>();
    for (const tag of effectiveTags) {
      slugs.add(tag.slug);
      if (tag.hidden) {
        hidden.push(tag);
      } else {
        visible.push(tag);
      }
    }
    return { visibleTags: visible, hiddenTags: hidden, attachedSlugs: slugs };
  }, [effectiveTags]);

  useEffect(() => {
    if (!addOpen || isGuest) {
      return;
    }
    const controller = new AbortController();
    apiClient
      .searchCommunityTags(debouncedQuery, 10, controller.signal)
      .then((res) => {
        if (!controller.signal.aborted) {
          setSuggestions(res);
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setSuggestions([]);
        }
      });
    return () => controller.abort();
  }, [addOpen, apiClient, debouncedQuery, isGuest]);

  useEffect(() => {
    if (addOpen) {
      inputRef.current?.focus();
    }
  }, [addOpen]);

  const handleVote = useCallback(
    async (slug: string, targetVote: -1 | 0 | 1) => {
      if (isGuest) return;
      const previous = effectiveTags;
      const currentTag = previous.find((tItem) => tItem.slug === slug);
      if (!currentTag) return;

      const prevVote = currentTag.userVote ?? 0;
      const delta = targetVote - prevVote;
      const optimisticNext = previous.map((tItem) => {
        if (tItem.slug !== slug) return tItem;
        const nextScore = tItem.voteScore + delta;
        return {
          ...tItem,
          voteScore: nextScore,
          userVote: targetVote,
          hidden: nextScore < 0 && targetVote === -1,
        };
      });

      setErrorMessage(null);
      setOverrideTags({ mediaId, tags: optimisticNext });
      setBusySlugs((prev) => {
        const next = new Set(prev);
        next.add(slug);
        return next;
      });

      try {
        const response = await apiClient.voteTitleTag(mediaId, slug, targetVote);
        setOverrideTags({ mediaId, tags: response.tags });
        updateCachedMediaTags(mediaId, response.tags);
      } catch (err: unknown) {
        setOverrideTags({ mediaId, tags: previous });
        setErrorMessage(getErrorMessage(err));
      } finally {
        setBusySlugs((prev) => {
          const next = new Set(prev);
          next.delete(slug);
          return next;
        });
      }
    },
    [apiClient, effectiveTags, isGuest, mediaId],
  );

  const attachTag = useCallback(
    async (payload: { slug?: string; label?: string }) => {
      if (isGuest || submittingAdd) return;
      setSubmittingAdd(true);
      setErrorMessage(null);
      try {
        const response = await apiClient.attachTitleTag(mediaId, payload);
        setOverrideTags({ mediaId, tags: response.tags });
        updateCachedMediaTags(mediaId, response.tags);
        setQuery('');
      } catch (err: unknown) {
        setErrorMessage(getErrorMessage(err));
      } finally {
        setSubmittingAdd(false);
      }
    },
    [apiClient, isGuest, mediaId, submittingAdd],
  );

  const trimmedQuery = query.trim();
  const candidateSlug = useMemo(() => normalizeCandidateSlug(trimmedQuery), [trimmedQuery]);
  const hasExactSuggestion = useMemo(
    () => suggestions.some((opt) => opt.slug === candidateSlug),
    [candidateSlug, suggestions],
  );
  const canCreateCustom =
    trimmedQuery.length >= 2 &&
    trimmedQuery.length <= 40 &&
    candidateSlug.length >= 2 &&
    !hasExactSuggestion;

  const handleSubmitNewTag = (event: FormEvent) => {
    event.preventDefault();
    if (!trimmedQuery) return;
    const exactOption = suggestions.find((opt) => opt.slug === candidateSlug);
    if (exactOption) {
      void attachTag({ slug: exactOption.slug });
    } else if (trimmedQuery.length >= 2) {
      void attachTag({ label: trimmedQuery });
    }
  };

  if (isGuest && visibleTags.length === 0) {
    return null;
  }

  return (
    <section className="space-y-2" data-testid="title-tags-section">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="inline-flex items-center gap-1.5 font-mono text-[10px] font-bold uppercase tracking-widest text-purple-300/75">
          <Tag className="h-3 w-3" aria-hidden="true" />
          <span>{t('titleViewer.tagsHeading')}</span>
        </h3>

        {!isGuest && (
          <button
            type="button"
            aria-expanded={addOpen}
            onClick={() => {
              setAddOpen((prev) => !prev);
              setErrorMessage(null);
            }}
            className="inline-flex items-center gap-1 rounded border border-purple-400/40 bg-[#14062B] px-2 py-0.5 text-[11px] font-semibold text-purple-200 transition hover:border-[#00E5FF] hover:text-[#00E5FF]"
          >
            {addOpen ? (
              <>
                <X className="h-3 w-3" aria-hidden="true" />
                <span>{t('titleViewer.tagsCloseAdd')}</span>
              </>
            ) : (
              <>
                <Plus className="h-3 w-3" aria-hidden="true" />
                <span>{t('titleViewer.tagsAddAction')}</span>
              </>
            )}
          </button>
        )}
      </div>

      {!isGuest && addOpen && (
        <div className="space-y-2 rounded border border-[#00E5FF]/35 bg-[#0D0620]/90 p-2.5">
          <form onSubmit={handleSubmitNewTag} className="flex items-center gap-2">
            <input
              ref={inputRef}
              type="text"
              value={query}
              maxLength={40}
              onChange={(e) => {
                setQuery(e.target.value);
                setErrorMessage(null);
              }}
              onKeyDown={(e) => {
                if (e.key === 'Escape') {
                  e.stopPropagation();
                  setAddOpen(false);
                }
              }}
              placeholder={t('titleViewer.tagsAddPlaceholder')}
              aria-label={t('titleViewer.tagsAddPlaceholder')}
              className="min-w-0 flex-1 rounded border border-purple-500/40 bg-[#14062B] px-2.5 py-1.5 text-xs text-white placeholder-purple-300/50 focus:border-[#00E5FF] focus:outline-none"
            />
            <button
              type="submit"
              disabled={submittingAdd || trimmedQuery.length < 2}
              className="rounded border border-[#39FF14]/65 bg-[#39FF14]/15 px-3 py-1.5 text-xs font-bold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118] disabled:opacity-40"
            >
              {t('titleViewer.tagsAddAction')}
            </button>
          </form>

          <div className="scrollbar-none flex max-h-24 flex-wrap gap-1.5 overflow-y-auto">
            {suggestions.map((option) => {
              const alreadyOnTitle = attachedSlugs.has(option.slug);
              return (
                <button
                  key={option.slug}
                  type="button"
                  disabled={submittingAdd}
                  onClick={() => void attachTag({ slug: option.slug })}
                  className={`inline-flex items-center gap-1 rounded border px-2 py-0.5 text-[11px] font-semibold transition disabled:opacity-50 ${
                    alreadyOnTitle
                      ? 'border-[#39FF14]/45 bg-[#39FF14]/10 text-[#39FF14]'
                      : 'border-purple-400/35 bg-[#1B0938] text-purple-100 hover:border-[#00E5FF] hover:text-[#00E5FF]'
                  }`}
                >
                  <span>{formatTagLabel(option.label)}</span>
                  {alreadyOnTitle ? (
                    <span className="text-[10px] opacity-80">· {t('titleViewer.tagsAlreadyAdded')}</span>
                  ) : option.usageCount > 0 ? (
                    <span className="font-mono text-[10px] text-purple-300/70">
                      ({option.usageCount})
                    </span>
                  ) : null}
                </button>
              );
            })}

            {canCreateCustom && (
              <button
                type="button"
                disabled={submittingAdd}
                onClick={() => void attachTag({ label: trimmedQuery })}
                className="inline-flex items-center gap-1 rounded border border-[#39FF14]/60 bg-[#14062B] px-2 py-0.5 text-[11px] font-bold text-[#39FF14] transition hover:bg-[#39FF14]/15 disabled:opacity-50"
              >
                <Plus className="h-3 w-3" aria-hidden="true" />
                <span>{t('titleViewer.tagsCreateOption', { label: trimmedQuery })}</span>
              </button>
            )}

            {suggestions.length === 0 && !canCreateCustom && trimmedQuery.length > 0 && (
              <span className="text-[11px] text-purple-300/70">{t('titleViewer.tagsNoMatches')}</span>
            )}
          </div>
        </div>
      )}

      {errorMessage && (
        <p role="alert" className="text-xs font-medium text-[#FF2E54]">
          {errorMessage}
        </p>
      )}

      {visibleTags.length > 0 ? (
        <div className="scrollbar-none flex max-h-32 flex-wrap gap-1.5 overflow-y-auto pr-1">
          {visibleTags.map((tag) => (
            <TagChip
              key={tag.slug}
              tag={tag}
              isGuest={isGuest}
              busy={busySlugs.has(tag.slug)}
              onBrowseTag={onBrowseTag}
              onVote={handleVote}
            />
          ))}
        </div>
      ) : !isGuest ? (
        <p className="text-xs text-purple-300/65">{t('titleViewer.tagsEmptySignedIn')}</p>
      ) : null}

      {!isGuest && hiddenTags.length > 0 && (
        <div className="space-y-1.5 pt-0.5">
          <button
            type="button"
            onClick={() => setShowHidden((prev) => !prev)}
            className="text-[11px] font-medium text-purple-300/65 underline decoration-purple-400/35 underline-offset-2 transition hover:text-purple-100"
          >
            {showHidden
              ? t('titleViewer.tagsHideHidden')
              : t('titleViewer.tagsShowHidden', { count: hiddenTags.length })}
          </button>

          {showHidden && (
            <div className="space-y-1">
              <p className="text-[11px] text-purple-300/60">{t('titleViewer.tagsHiddenHint')}</p>
              <div className="flex flex-wrap gap-1.5">
                {hiddenTags.map((tag) => (
                  <TagChip
                    key={tag.slug}
                    tag={tag}
                    isGuest={false}
                    busy={busySlugs.has(tag.slug)}
                    onBrowseTag={onBrowseTag}
                    onVote={handleVote}
                  />
                ))}
              </div>
            </div>
          )}
        </div>
      )}
    </section>
  );
});
