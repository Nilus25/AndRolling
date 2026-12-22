import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import { WatchlistBar } from '../WatchlistBar';
import { WatchlistBrowser } from '../WatchlistBrowser';

const baseProps = {
  items: [],
  totalItems: 12,
  hasMore: false,
  loading: false,
  loadingMore: false,
  sortBy: 'DEFAULT' as const,
  sortDir: 'DESC' as const,
  quickSearch: '',
  listResetKey: 'k',
  onQuickSearchChange: vi.fn(),
  onChangeSort: vi.fn(),
  onLoadMore: vi.fn(),
  onToggleSeen: vi.fn(),
};

describe('WatchlistBrowser header', () => {
  it('displays the active watchlist title and owner above the Room and Sort buttons', () => {
    render(
      <I18nProvider>
        <WatchlistBrowser
          {...baseProps}
          listTitle="IMDb Top 250"
          listOwner="Official"
          onOpenRoom={vi.fn()}
          pendingRoomSuggestionsCount={2}
        />
      </I18nProvider>,
    );

    const titleEl = screen.getByText('IMDb Top 250');
    const roomButton = screen.getByRole('button', {
      name: /Open watchlist room \(2 pending suggestions\)/i,
    });
    expect(titleEl).toBeInTheDocument();
    expect(screen.getByText('by Official')).toBeInTheDocument();
    expect(screen.getByText('12')).toBeInTheDocument();
    expect(
      Boolean(titleEl.compareDocumentPosition(roomButton) & Node.DOCUMENT_POSITION_FOLLOWING),
    ).toBe(true);
  });

  it('displays only the list title when owner is omitted (virtual lists)', () => {
    render(<WatchlistBrowser {...baseProps} listTitle="Watched" />);

    expect(screen.getByText('Watched')).toBeInTheDocument();
    expect(screen.queryByText(/^by /)).not.toBeInTheDocument();
  });

  it('falls back to default Watchlist label when listTitle is omitted', () => {
    render(<WatchlistBrowser {...baseProps} />);

    expect(screen.getByText('Watchlist')).toBeInTheDocument();
  });

  it('shows incoming friend request badge on the Manage button in WatchlistBar when signed in', () => {
    render(
      <I18nProvider>
        <WatchlistBar
          watchlists={[]}
          publicWatchlists={[]}
          selectedWatchlistId={null}
          isGuest={false}
          onSelectWatchlist={vi.fn()}
          onOpenLibrary={vi.fn()}
          incomingFriendRequestsCount={2}
          onSubscribePublic={vi.fn().mockResolvedValue(true)}
          onUnsubscribe={vi.fn().mockResolvedValue(true)}
          stats={null}
        />
      </I18nProvider>,
    );

    const manageButton = screen.getByRole('button', {
      name: /Manage watchlists \(2 pending friend requests\)/i,
    });
    expect(manageButton).toBeInTheDocument();
    expect(screen.getByTestId('manage-friend-requests-badge')).toHaveTextContent('2');
  });

  it('hides the friend request badge in Guest Mode or when count is zero', () => {
    render(
      <I18nProvider>
        <WatchlistBar
          watchlists={[]}
          publicWatchlists={[]}
          selectedWatchlistId={null}
          isGuest={true}
          onSelectWatchlist={vi.fn()}
          onOpenLibrary={vi.fn()}
          incomingFriendRequestsCount={3}
          onSubscribePublic={vi.fn().mockResolvedValue(true)}
          onUnsubscribe={vi.fn().mockResolvedValue(true)}
          stats={null}
        />
      </I18nProvider>,
    );

    expect(screen.queryByTestId('manage-friend-requests-badge')).not.toBeInTheDocument();
  });
});
