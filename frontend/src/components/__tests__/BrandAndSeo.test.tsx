import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { AuthPanel } from '../AuthPanel';
import { BrandHeader } from '../ui/BrandHeader';

describe('BrandHeader & AuthPanel SEO entry', () => {
  it('renders And... Rolling! as the visible UI wordmark', () => {
    render(<BrandHeader />);
    expect(screen.getByRole('heading', { level: 1, name: 'And... Rolling!' })).toBeInTheDocument();
  });

  it('links from the Neon Lobby to the IMDb CSV export guide', () => {
    render(
      <AuthPanel
        onLogin={vi.fn()}
        onRegister={vi.fn()}
        onEnterAsGuest={vi.fn()}
        error={null}
      />,
    );
    const guideLink = screen.getByRole('link', { name: /how to export your imdb watchlist/i });
    expect(guideLink).toHaveAttribute('href', '/how-to-export-imdb-watchlist?lang=en');
    const helpLink = screen.getByRole('link', { name: /help & faq/i });
    expect(helpLink).toHaveAttribute('href', '/help?lang=en');
  });
});
