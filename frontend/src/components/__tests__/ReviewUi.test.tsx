import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import type { MediaItemResponse } from '../../types/api';
import { FiveStarDisplay, ReviewModal } from '../ReviewModal';
import { UndoToast } from '../UndoToast';
import { WatchlistRow } from '../WatchlistRow';

function makeItem(overrides: Partial<MediaItemResponse> = {}): MediaItemResponse {
  return {
    id: 'media-1',
    imdbId: 'tt0111161',
    title: 'The Shawshank Redemption',
    originalTitle: null,
    director: 'Frank Darabont',
    releaseYear: 1994,
    rating: 9.3,
    runtimeMinutes: 142,
    numVotes: 2900000,
    appRating: 8.33,
    appRatingCount: 12,
    userRating: null,
    lastWatchedAt: null,
    mediaType: 'Movie',
    imdbUrl: 'https://www.imdb.com/title/tt0111161/',
    genres: ['Drama'],
    ...overrides,
  };
}

describe('F-11 Personal Reviews & App Ratings UI', () => {
  it('renders 5 stars using exact percentage clipPath widths ignoring gaps', () => {
    const { container } = render(<FiveStarDisplay ratingOutOfTen={8.7} />);
    const rects = container.querySelectorAll('defs rect');
    expect(rects).toHaveLength(5);
    expect(rects[0]).toHaveAttribute('width', '100%');
    expect(rects[1]).toHaveAttribute('width', '100%');
    expect(rects[2]).toHaveAttribute('width', '100%');
    expect(rects[3]).toHaveAttribute('width', '100%');
    expect(rects[4]).toHaveAttribute('width', '35%');
  });

  it('hides review button on unseen items, shows purple button on seen items, and renders single score without duplicate appRating badge', () => {
    const onOpenReview = vi.fn();
    const { rerender } = render(
      <WatchlistRow
        item={makeItem({ rating: 8.33, numVotes: 12, appRating: 8.33, appRatingCount: 12 })}
        seen={false}
        onToggleSeen={vi.fn()}
        onOpenReview={onOpenReview}
      />,
    );

    expect(screen.getAllByText('8.33')).toHaveLength(1);
    expect(screen.getByText('12')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Review: The Shawshank Redemption/i })).toBeNull();

    rerender(
      <WatchlistRow
        item={makeItem({ userRating: 8.7 })}
        seen
        onToggleSeen={vi.fn()}
        onOpenReview={onOpenReview}
      />,
    );
    const reviewBtn = screen.getByRole('button', { name: /Review: The Shawshank Redemption/i });
    expect(reviewBtn).toHaveTextContent('8.7');
    fireEvent.click(reviewBtn);
    expect(onOpenReview).toHaveBeenCalledTimes(1);

    rerender(
      <WatchlistRow
        item={makeItem({ userRating: 8.7 })}
        seen
        isGuest
        onToggleSeen={vi.fn()}
        onOpenReview={onOpenReview}
      />,
    );
    expect(screen.getByText('9.3')).toBeInTheDocument();
    expect(screen.queryByText(/8\.33/)).toBeNull();
    expect(screen.queryByRole('button', { name: /Review: The Shawshank Redemption/i })).toBeNull();
  });

  it('renders Review secondary action separated from Undo in UndoToast on pushed and redone', () => {
    const onReview = vi.fn();
    const undo = vi.fn().mockResolvedValue(undefined);
    const { rerender } = render(
      <UndoToast
        stack={{
          enabled: true,
          push: vi.fn(),
          undo,
          redo: vi.fn().mockResolvedValue(undefined),
          clear: vi.fn(),
          dismissNotice: vi.fn(),
          canUndo: true,
          canRedo: false,
          busy: false,
          notice: {
            id: 1,
            kind: 'pushed',
            label: 'Seen "The Shawshank Redemption"',
            secondaryAction: { label: 'Review', onClick: onReview },
          },
        }}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Review' }));
    expect(onReview).toHaveBeenCalledTimes(1);
    expect(undo).not.toHaveBeenCalled();

    rerender(
      <UndoToast
        stack={{
          enabled: true,
          push: vi.fn(),
          undo,
          redo: vi.fn().mockResolvedValue(undefined),
          clear: vi.fn(),
          dismissNotice: vi.fn(),
          canUndo: true,
          canRedo: false,
          busy: false,
          notice: {
            id: 2,
            kind: 'redone',
            label: 'Seen "The Shawshank Redemption"',
            secondaryAction: { label: 'Review', onClick: onReview },
          },
        }}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Review' }));
    expect(onReview).toHaveBeenCalledTimes(2);
  });

  it('shows Edit only on the latest review in ReviewModal (Option B)', async () => {
    const apiClient = {
      getMediaReviews: vi.fn().mockResolvedValue({
        mediaId: 'media-1',
        appRating: 8.33,
        appRatingCount: 12,
        userRating: 9.0,
        reviews: [
          {
            id: 'rev-2',
            mediaId: 'media-1',
            rating: 9.0,
            reviewText: 'Latest rewatch',
            watchedAt: '2026-12-01',
            createdAt: '2026-12-01T10:00:00Z',
            updatedAt: '2026-12-01T10:00:00Z',
          },
          {
            id: 'rev-1',
            mediaId: 'media-1',
            rating: 7.5,
            reviewText: 'Older watch',
            watchedAt: '2025-05-01',
            createdAt: '2025-05-01T10:00:00Z',
            updatedAt: '2025-05-01T10:00:00Z',
          },
        ],
      }),
    } as unknown as ApiClient;

    render(
      <ReviewModal
        item={makeItem({ userRating: 9.0 })}
        apiClient={apiClient}
        onClose={vi.fn()}
        onUpdated={vi.fn()}
      />,
    );

    await waitFor(() => {
      expect(screen.getByText('Latest rewatch')).toBeInTheDocument();
    });
    expect(screen.getByText('Older watch')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: 'Edit' })).toHaveLength(1);
  });

  it('requires confirmation before deleting a review', async () => {
    const deleteReview = vi.fn().mockResolvedValue(undefined);
    const apiClient = {
      getMediaReviews: vi.fn().mockResolvedValue({
        mediaId: 'tt0111161',
        summary: { userRating: 9.0, reviewCount: 1, lastWatchedAt: '2026-04-02' },
        reviews: [
          {
            id: 'rev-1',
            mediaId: 'tt0111161',
            rating: 9.0,
            reviewText: 'Great film',
            watchedAt: '2026-04-02',
            createdAt: '2026-04-02T10:00:00Z',
            updatedAt: '2026-04-02T10:00:00Z',
          },
        ],
      }),
      deleteReview,
    } as unknown as ApiClient;

    render(
      <ReviewModal
        item={makeItem({ userRating: 9.0 })}
        apiClient={apiClient}
        onClose={vi.fn()}
        onUpdated={vi.fn()}
      />,
    );

    await waitFor(() => {
      expect(screen.getByText('Great film')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Delete 2026-04-02' }));
    expect(deleteReview).not.toHaveBeenCalled();
    expect(screen.getByText('Delete review?')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByText('Delete review?')).not.toBeInTheDocument();
    expect(deleteReview).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Delete 2026-04-02' }));
    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    await waitFor(() => {
      expect(deleteReview).toHaveBeenCalledWith('rev-1');
    });
  });

  it('supports up to 10000 characters and clamps long reviews with Show more toggle', async () => {
    const longEssay = 'Cinema essay line. '.repeat(30);
    const apiClient = {
      getMediaReviews: vi.fn().mockResolvedValue({
        mediaId: 'tt0111161',
        summary: { userRating: 9.0, reviewCount: 1, lastWatchedAt: '2026-04-02' },
        reviews: [
          {
            id: 'rev-long',
            mediaId: 'tt0111161',
            rating: 9.0,
            reviewText: longEssay,
            watchedAt: '2026-04-02',
            createdAt: '2026-04-02T10:00:00Z',
            updatedAt: '2026-04-02T10:00:00Z',
          },
        ],
      }),
    } as unknown as ApiClient;

    render(
      <ReviewModal
        item={makeItem({ userRating: 9.0 })}
        apiClient={apiClient}
        onClose={vi.fn()}
        onUpdated={vi.fn()}
      />,
    );

    const textarea = screen.getByLabelText('Quick review');
    expect(textarea).toHaveAttribute('maxLength', '10000');

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Show more' })).toBeInTheDocument();
    });
    fireEvent.click(screen.getByRole('button', { name: 'Show more' }));
    expect(screen.getByRole('button', { name: 'Show less' })).toBeInTheDocument();
  });
});
