import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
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
  it('displays the active watchlist title and owner when provided', () => {
    render(
      <WatchlistBrowser
        {...baseProps}
        listTitle="IMDb Top 250"
        listOwner="Official"
      />,
    );

    expect(screen.getByText('IMDb Top 250')).toBeInTheDocument();
    expect(screen.getByText('by Official')).toBeInTheDocument();
    expect(screen.getByText('12')).toBeInTheDocument();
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
});
