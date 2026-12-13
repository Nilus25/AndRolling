import { useEffect, useId, useState, type FormEvent } from 'react';
import { Calendar, Pencil, Star, Trash2, X } from 'lucide-react';
import { useI18n } from '../i18n';
import { telemetry } from '../telemetry';
import type { ApiClient } from '../api/client';
import type { MediaItemResponse, MediaReviewsResponse, ReviewResponse } from '../types/api';
import { TitleMetaPreview, TitleOriginalSubtitle } from './TitleMetaPreview';
import { acquireModalBackdropLock } from '../utils/modalLock';
import { ConfirmDialog } from './ui/ConfirmDialog';

const MAX_REVIEW_CHARS = 10000;
const REVIEW_COLLAPSE_THRESHOLD = 280;
const STAR_PATH =
  'M12 2.25l2.95 5.98 6.6.96-4.77 4.65 1.13 6.57L12 17.31l-5.91 3.1 1.13-6.57L2.45 9.19l6.6-.96L12 2.25z';

function ReviewNoteText({ text }: { text: string }) {
  const { t } = useI18n();
  const [expanded, setExpanded] = useState(false);
  const lineCount = text.split('\n').length;
  const shouldClamp = text.length > REVIEW_COLLAPSE_THRESHOLD || lineCount > 5;

  return (
    <div className="mt-1.5">
      <p
        className={`whitespace-pre-wrap break-words text-purple-100/90 ${
          shouldClamp && !expanded ? 'line-clamp-5' : ''
        }`}
      >
        {text}
      </p>
      {shouldClamp && (
        <button
          type="button"
          onClick={() => setExpanded((prev) => !prev)}
          className="mt-1 text-[11px] font-bold text-[#00E5FF] transition hover:underline"
        >
          {expanded ? t('review.showLess') : t('review.showMore')}
        </button>
      )}
    </div>
  );
}

interface FiveStarDisplayProps {
  ratingOutOfTen: number | null;
}

export function FiveStarDisplay({ ratingOutOfTen }: FiveStarDisplayProps) {
  const baseId = useId();
  const starValue = ratingOutOfTen === null ? 0 : Math.max(0, Math.min(5, ratingOutOfTen / 2));

  return (
    <div className="inline-flex items-center gap-1" aria-hidden="true">
      {[0, 1, 2, 3, 4].map((index) => {
        const fillFraction = Math.max(0, Math.min(1, starValue - index));
        const fillPercent = Math.round(fillFraction * 1000) / 10;
        const clipId = `${baseId}-star-${index}`;
        return (
          <svg key={index} viewBox="0 0 24 24" className="h-5 w-5 shrink-0">
            <defs>
              <clipPath id={clipId}>
                <rect x="0" y="0" width={`${fillPercent}%`} height="24" />
              </clipPath>
            </defs>
            <path
              d={STAR_PATH}
              fill="rgba(155, 107, 255, 0.14)"
              stroke="rgba(155, 107, 255, 0.45)"
              strokeWidth="1.5"
              strokeLinejoin="round"
            />
            {fillPercent > 0 && (
              <path
                d={STAR_PATH}
                fill="#FFE600"
                stroke="#FFE600"
                strokeWidth="1.2"
                strokeLinejoin="round"
                clipPath={`url(#${clipId})`}
              />
            )}
          </svg>
        );
      })}
    </div>
  );
}

interface ReviewModalProps {
  item: MediaItemResponse | null;
  apiClient: ApiClient;
  onClose: () => void;
  onUpdated: (
    mediaId: string,
    summary: {
      appRating: number | null;
      appRatingCount: number;
      userRating: number | null;
      lastWatchedAt: string | null;
    },
  ) => void;
}

function todayIsoDate(): string {
  return new Date().toISOString().slice(0, 10);
}

function yesterdayIsoDate(): string {
  const date = new Date();
  date.setUTCDate(date.getUTCDate() - 1);
  return date.toISOString().slice(0, 10);
}

function parseOneDecimalRating(raw: string): { valid: boolean; value: number | null } {
  const trimmed = raw.trim();
  if (!trimmed) {
    return { valid: true, value: null };
  }
  if (!/^\d{1,2}(\.\d)?$/.test(trimmed)) {
    return { valid: false, value: null };
  }
  const parsed = Number(trimmed);
  if (!Number.isFinite(parsed) || parsed < 0 || parsed > 10) {
    return { valid: false, value: null };
  }
  return { valid: true, value: Math.round(parsed * 10) / 10 };
}

export function ReviewModal({ item, apiClient, onClose, onUpdated }: ReviewModalProps) {
  const { t } = useI18n();
  const itemId = item?.id ?? null;
  const [prevItemId, setPrevItemId] = useState<string | null>(itemId);
  const [settledItemId, setSettledItemId] = useState<string | null>(null);
  const [data, setData] = useState<MediaReviewsResponse | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [editingReviewId, setEditingReviewId] = useState<string | null>(null);
  const [ratingInput, setRatingInput] = useState('');
  const [reviewTextInput, setReviewTextInput] = useState('');
  const [watchedAtInput, setWatchedAtInput] = useState('');
  const [deleteReviewId, setDeleteReviewId] = useState<string | null>(null);

  if (prevItemId !== itemId) {
    setPrevItemId(itemId);
    setData(null);
    setError(null);
    setEditingReviewId(null);
    setRatingInput('');
    setReviewTextInput('');
    setWatchedAtInput('');
    setDeleteReviewId(null);
  }

  useEffect(() => {
    if (!item) return;
    const controller = new AbortController();

    apiClient
      .getMediaReviews(item.id, controller.signal)
      .then((res) => {
        if (controller.signal.aborted) return;
        setData(res);
        setSettledItemId(item.id);
      })
      .catch((err: unknown) => {
        if (!controller.signal.aborted) {
          setError(err instanceof Error ? err.message : 'Failed to load reviews');
          setSettledItemId(item.id);
        }
      });

    return () => controller.abort();
  }, [apiClient, item]);

  const loading = Boolean(itemId) && settledItemId !== itemId;

  useEffect(() => {
    if (!item) return;
    const releaseLock = acquireModalBackdropLock();
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      releaseLock();
    };
  }, [item, onClose]);

  if (!item) return null;

  const parsedRating = parseOneDecimalRating(ratingInput);
  const previewRating = parsedRating.valid ? parsedRating.value : null;
  const previewStars = previewRating === null ? '0.00' : (previewRating / 2).toFixed(2);
  const reviews = data?.reviews ?? [];

  const syncAfterMutation = async () => {
    const refreshed = await apiClient.getMediaReviews(item.id);
    setData(refreshed);
    const latestDate = refreshed.reviews[0]?.watchedAt ?? null;
    onUpdated(item.id, {
      appRating: refreshed.appRating,
      appRatingCount: refreshed.appRatingCount,
      userRating: refreshed.userRating,
      lastWatchedAt: latestDate,
    });
  };

  const resetForm = () => {
    setEditingReviewId(null);
    setRatingInput('');
    setReviewTextInput('');
    setWatchedAtInput('');
  };

  const startEditingLatest = (review: ReviewResponse) => {
    setEditingReviewId(review.id);
    setRatingInput(review.rating !== null ? review.rating.toFixed(1) : '');
    setReviewTextInput(review.reviewText ?? '');
    setWatchedAtInput(review.watchedAt ?? '');
    setError(null);
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!parsedRating.valid) {
      setError(t('review.validationRating'));
      return;
    }
    const trimmedText = reviewTextInput.trim();
    if (parsedRating.value === null && !trimmedText) {
      setError(t('review.validationEmpty'));
      return;
    }

    setSaving(true);
    setError(null);
    try {
      const payload = {
        rating: parsedRating.value,
        reviewText: trimmedText || null,
        watchedAt: watchedAtInput || null,
      };
      if (editingReviewId) {
        await apiClient.updateReview(editingReviewId, payload);
      } else {
        await apiClient.createReview(item.id, payload);
        telemetry.trackEvent('title_action', {
          action: parsedRating.value !== null ? 'rate_title' : 'review_create',
          surface: 'review_modal',
        });
      }
      resetForm();
      await syncAfterMutation();
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to save review');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteReview = async (reviewId: string) => {
    setSaving(true);
    setError(null);
    try {
      await apiClient.deleteReview(reviewId);
      telemetry.trackEvent('title_action', { action: 'review_delete', surface: 'review_modal' });
      if (editingReviewId === reviewId) {
        resetForm();
      }
      await syncAfterMutation();
      setDeleteReviewId(null);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to delete review');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`${t('review.modalTitle')}: ${item.title}`}
      className="fixed inset-0 z-50 flex items-center justify-center bg-[#04010C]/85 p-4"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="relative flex max-h-[90vh] w-full max-w-lg flex-col overflow-hidden rounded-2xl border-2 border-[#9B6BFF]/65 bg-[#14062B] text-white shadow-[0_0_40px_rgba(155,107,255,0.3)]">
        <div className="flex items-start justify-between gap-3 border-b border-[#9B6BFF]/30 bg-[#1B0938] px-5 py-4">
          <div className="min-w-0">
            <p className="text-[11px] font-extrabold uppercase tracking-widest text-[#C8B2FF]">
              {t('review.modalTitle')}
            </p>
            <h2 className="truncate text-lg font-extrabold text-white">{item.title}</h2>
            <TitleOriginalSubtitle item={item} className="truncate text-xs italic text-purple-200/70" />
            <TitleMetaPreview
              item={item}
              className="mt-1 text-xs font-semibold text-purple-200/80"
            />
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label={t('review.closeModal')}
            className="rounded-lg border border-[#9B6BFF]/40 bg-[#14062B] p-1.5 text-purple-200 transition hover:border-[#9B6BFF] hover:text-white"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <div className="scrollbar-none flex-1 space-y-4 overflow-y-auto px-5 py-4">
          {error && (
            <div className="rounded-xl border border-[#FF2E54]/60 bg-[#FF2E54]/10 px-3 py-2 text-xs font-semibold text-[#FF8CA0]">
              {error}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-3">
            <div className="grid gap-3 sm:grid-cols-2">
              <div>
                <label
                  htmlFor="review-rating-input"
                  className="mb-1 block text-xs font-bold text-[#C8B2FF]"
                >
                  {t('review.ratingLabel')}
                </label>
                <input
                  id="review-rating-input"
                  type="number"
                  min="0"
                  max="10"
                  step="0.1"
                  inputMode="decimal"
                  value={ratingInput}
                  onChange={(e) => setRatingInput(e.target.value)}
                  placeholder={t('review.ratingPlaceholder')}
                  className="w-full rounded-xl border border-[#9B6BFF]/45 bg-[#090118] px-3 py-2 text-sm font-bold text-[#FFE600] placeholder:font-normal placeholder:text-purple-200/35 focus:border-[#9B6BFF] focus:outline-none"
                />
                <div className="mt-2 flex items-center justify-between gap-2">
                  <FiveStarDisplay ratingOutOfTen={previewRating} />
                  <span className="text-[11px] font-semibold text-purple-200/75">
                    {t('review.starsHint', { stars: previewStars })}
                  </span>
                </div>
              </div>

              <div>
                <div className="mb-1 flex items-center justify-between gap-2">
                  <label
                    htmlFor="review-watched-at"
                    className="text-xs font-bold text-[#C8B2FF]"
                  >
                    {t('review.watchedAtLabel')}
                  </label>
                  <div className="flex items-center gap-2.5">
                    <button
                      type="button"
                      onClick={() => setWatchedAtInput(yesterdayIsoDate())}
                      className="text-[11px] font-bold text-[#C8B2FF] underline decoration-[#9B6BFF]/60 underline-offset-2 hover:text-white"
                    >
                      {t('review.watchedAtYesterday')}
                    </button>
                    <button
                      type="button"
                      onClick={() => setWatchedAtInput(todayIsoDate())}
                      className="text-[11px] font-bold text-[#C8B2FF] underline decoration-[#9B6BFF]/60 underline-offset-2 hover:text-white"
                    >
                      {t('review.watchedAtToday')}
                    </button>
                  </div>
                </div>
                <div className="relative">
                  <input
                    id="review-watched-at"
                    type="date"
                    value={watchedAtInput}
                    onChange={(e) => setWatchedAtInput(e.target.value)}
                    style={{ colorScheme: 'dark' }}
                    className="w-full rounded-xl border border-[#9B6BFF]/45 bg-[#090118] px-3 py-2 text-sm text-white focus:border-[#9B6BFF] focus:outline-none"
                  />
                </div>
              </div>
            </div>

            <div>
              <div className="mb-1 flex items-center justify-between">
                <label htmlFor="review-note-input" className="text-xs font-bold text-[#C8B2FF]">
                  {t('review.noteLabel')}
                </label>
                <span className="text-[11px] text-purple-200/60">
                  {reviewTextInput.length} / {MAX_REVIEW_CHARS}
                </span>
              </div>
              <textarea
                id="review-note-input"
                rows={3}
                maxLength={MAX_REVIEW_CHARS}
                value={reviewTextInput}
                onChange={(e) => setReviewTextInput(e.target.value)}
                placeholder={t('review.notePlaceholder')}
                className="w-full resize-none rounded-xl border border-[#9B6BFF]/45 bg-[#090118] px-3 py-2 text-sm text-white placeholder:text-purple-200/35 focus:border-[#9B6BFF] focus:outline-none"
              />
            </div>

            <div className="flex items-center justify-end gap-2">
              {editingReviewId && (
                <button
                  type="button"
                  onClick={resetForm}
                  className="rounded-xl border border-purple-300/30 bg-[#090118] px-3 py-2 text-xs font-bold text-purple-200 transition hover:border-purple-300/60 hover:text-white"
                >
                  {t('review.cancelEdit')}
                </button>
              )}
              <button
                type="submit"
                disabled={saving}
                className="rounded-xl border-2 border-[#9B6BFF] bg-[#9B6BFF] px-4 py-2 text-xs font-extrabold uppercase tracking-wider text-[#090118] shadow-[0_0_16px_rgba(155,107,255,0.45)] transition hover:bg-[#B38CFF] disabled:opacity-50"
              >
                {editingReviewId ? t('review.update') : t('review.save')}
              </button>
            </div>
          </form>

          <div className="border-t border-[#9B6BFF]/25 pt-3">
            <h3 className="mb-2 text-xs font-extrabold uppercase tracking-wider text-[#C8B2FF]">
              {t('review.historyTitle')}
            </h3>
            {loading ? (
              <p className="text-xs text-purple-200/60">...</p>
            ) : reviews.length === 0 ? (
              <p className="text-xs text-purple-200/60">{t('review.historyEmpty')}</p>
            ) : (
              <ul className="space-y-2">
                {reviews.map((rev, index) => (
                  <li
                    key={rev.id}
                    className="rounded-xl border border-[#9B6BFF]/30 bg-[#090118]/90 px-3 py-2.5 text-xs"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2.5">
                        <span className="inline-flex items-center gap-1 font-semibold text-purple-200/80">
                          <Calendar className="h-3 w-3 text-[#C8B2FF]" aria-hidden="true" />
                          {rev.watchedAt ?? t('review.watchedAtUnknown')}
                        </span>
                        {rev.rating !== null && (
                          <span className="inline-flex items-center gap-1 font-extrabold text-[#FFE600]">
                            <Star className="h-3 w-3 fill-[#FFE600]" aria-hidden="true" />
                            {rev.rating.toFixed(1)}
                          </span>
                        )}
                      </div>
                      <div className="flex items-center gap-1.5">
                        {index === 0 && (
                          <button
                            type="button"
                            disabled={saving}
                            onClick={() => startEditingLatest(rev)}
                            className="inline-flex items-center gap-1 rounded-full border border-[#9B6BFF]/45 px-2 py-0.5 text-[10px] font-bold text-[#C8B2FF] transition hover:border-[#9B6BFF] hover:bg-[#9B6BFF]/15"
                          >
                            <Pencil className="h-2.5 w-2.5" aria-hidden="true" />
                            <span>{t('review.editLatest')}</span>
                          </button>
                        )}
                        <button
                          type="button"
                          disabled={saving}
                          onClick={() => setDeleteReviewId(rev.id)}
                          aria-label={`${t('review.delete')} ${rev.watchedAt}`}
                          className="inline-flex items-center gap-1 rounded-full border border-[#FF2E54]/40 px-2 py-0.5 text-[10px] font-bold text-[#FF8CA0] transition hover:border-[#FF2E54] hover:bg-[#FF2E54]/15"
                        >
                          <Trash2 className="h-2.5 w-2.5" aria-hidden="true" />
                          <span>{t('review.delete')}</span>
                        </button>
                      </div>
                    </div>
                    {rev.reviewText && <ReviewNoteText text={rev.reviewText} />}
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </div>

      {deleteReviewId && (
        <ConfirmDialog
          title={t('review.confirmDeleteTitle')}
          description={t('review.confirmDeleteDesc')}
          confirmLabel={t('review.delete')}
          busy={saving}
          onConfirm={() => handleDeleteReview(deleteReviewId)}
          onCancel={() => {
            if (!saving) setDeleteReviewId(null);
          }}
        />
      )}
    </div>
  );
}
