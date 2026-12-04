import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n/I18nContext';
import type { WatchlistResponse, WatchlistTagResponse } from '../../types/api';
import { AdminPage } from '../AdminPage';

const OFFICIAL_LIST: WatchlistResponse = {
  id: 'official-1',
  name: 'IMDb Top Sci-Fi',
  itemCount: 50,
  updatedAt: '2026-12-01T12:00:00Z',
  owned: false,
  ownerName: 'AndRolling',
  visibility: 'PUBLIC',
  shareCode: null,
  official: true,
  pinned: false,
  tags: [{ slug: 'sci-fi', label: 'Sci-Fi', curated: true }],
  tagLinks: [],
};

const CURATED_TAGS: WatchlistTagResponse[] = [
  { slug: 'fantasy', label: 'Fantasy', curated: true },
  { slug: 'sci-fi', label: 'Sci-Fi', curated: true },
];

function createMockClient(): ApiClient {
  return {
    getAdminOverview: vi.fn().mockResolvedValue({
      totalUsers: 2,
      totalAdmins: 1,
      totalWatchlists: 3,
      officialWatchlists: 1,
      totalMediaItems: 100,
    }),
    listAdminUsers: vi.fn().mockResolvedValue([]),
    listOfficialWatchlistsAdmin: vi.fn().mockResolvedValue([OFFICIAL_LIST]),
    listAdminCuratedTags: vi.fn().mockResolvedValue(CURATED_TAGS),
    searchWatchlistTags: vi.fn().mockResolvedValue(CURATED_TAGS),
    setAdminOfficialWatchlistTags: vi.fn().mockResolvedValue({
      ...OFFICIAL_LIST,
      tags: CURATED_TAGS,
      tagLinks: [{ parentSlug: 'fantasy', childSlug: 'sci-fi' }],
    }),
    createAdminTag: vi.fn().mockImplementation(async (label: string, curated: boolean) => ({
      slug: label.toLowerCase().replace(/\s+/g, '-'),
      label,
      curated,
    })),
    addAdminCuratedTag: vi.fn().mockResolvedValue({
      slug: 'space-opera',
      label: 'Space Opera',
      curated: true,
    }),
    setAdminTagCurated: vi.fn().mockResolvedValue({
      slug: 'fantasy',
      label: 'Fantasy',
      curated: false,
    }),
  } as unknown as ApiClient;
}

describe('AdminPage', () => {
  beforeEach(() => {
    window.localStorage.clear();
  });

  it('edits official watchlist tags and tag dependency links in modal', async () => {
    const user = userEvent.setup();
    const apiClient = createMockClient();

    render(
      <I18nProvider>
        <AdminPage
          userDetails={{
            id: 'admin-1',
            name: 'boss',
            role: 'ADMIN',
            queryFlavor: 'NETFLIX_AND_CHILL',
            unseenLastGeneratedPrompt: null,
            seenItems: [],
          }}
          authLoading={false}
          onBackToApp={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    const officialsToggle = await screen.findByRole('button', { name: 'Official Watchlists (1)' });
    await user.click(officialsToggle);
    await screen.findByText('IMDb Top Sci-Fi');
    await user.click(screen.getByRole('button', { name: 'Tags' }));

    await screen.findByText('Edit Official Watchlist Tags');
    expect(screen.getByText('How this list will be filed')).toBeInTheDocument();
    await user.click(await screen.findByRole('button', { name: '+ Fantasy' }));

    const parentSelect = screen.getByRole('combobox', { name: /\+ Under Sci-Fi/ });
    await user.selectOptions(parentSelect, 'fantasy');
    expect(screen.getByRole('button', { name: 'Unlink Fantasy from Sci-Fi' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Save tags' }));

    await waitFor(() => {
      expect(apiClient.setAdminOfficialWatchlistTags).toHaveBeenCalledWith(
        'official-1',
        ['sci-fi', 'fantasy'],
        [{ parentSlug: 'fantasy', childSlug: 'sci-fi' }],
      );
    });
    expect(await screen.findByText('Updated tags for "IMDb Top Sci-Fi".')).toBeInTheDocument();
  });

  it('lists, adds, and un-curates curated tags', async () => {
    const user = userEvent.setup();
    const apiClient = createMockClient();

    render(
      <I18nProvider>
        <AdminPage
          userDetails={{
            id: 'admin-1',
            name: 'boss',
            role: 'ADMIN',
            queryFlavor: 'NETFLIX_AND_CHILL',
            unseenLastGeneratedPrompt: null,
            seenItems: [],
          }}
          authLoading={false}
          onBackToApp={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    const tagsToggle = await screen.findByRole('button', { name: 'Curated Tags (2)' });
    await user.click(tagsToggle);
    await user.type(
      screen.getByPlaceholderText('New tag label (e.g. Cyberpunk)'),
      'Space Opera',
    );
    await user.click(screen.getByRole('button', { name: 'Add Curated' }));

    await waitFor(() => {
      expect(apiClient.createAdminTag).toHaveBeenCalledWith('Space Opera', true);
    });
    expect(await screen.findByText('Curated Tags (3)')).toBeInTheDocument();

    await user.type(
      screen.getByPlaceholderText('New tag label (e.g. Cyberpunk)'),
      'Time Travel',
    );
    await user.click(screen.getByRole('button', { name: 'Add Normal' }));
    await waitFor(() => {
      expect(apiClient.createAdminTag).toHaveBeenCalledWith('Time Travel', false);
    });
    expect(await screen.findByText('Added searchable tag "Time Travel".')).toBeInTheDocument();
    expect(screen.getByText('Curated Tags (3)')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Remove Fantasy from curated tags' }));
    await waitFor(() => {
      expect(apiClient.setAdminTagCurated).toHaveBeenCalledWith('fantasy', false);
    });
    expect(await screen.findByText('Curated Tags (2)')).toBeInTheDocument();
  });

  it('starts all operations panels collapsed and remembers open state in localStorage', async () => {
    const user = userEvent.setup();
    const apiClient = createMockClient();

    const { unmount } = render(
      <I18nProvider>
        <AdminPage
          userDetails={{
            id: 'admin-1',
            name: 'boss',
            role: 'ADMIN',
            queryFlavor: 'NETFLIX_AND_CHILL',
            unseenLastGeneratedPrompt: null,
            seenItems: [],
          }}
          authLoading={false}
          onBackToApp={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    const overviewToggle = await screen.findByRole('button', { name: 'System Overview' });
    expect(overviewToggle).toHaveAttribute('aria-expanded', 'false');
    expect(screen.getByRole('button', { name: 'Official Watchlists (1)' })).toHaveAttribute('aria-expanded', 'false');
    expect(screen.getByRole('button', { name: 'Curated Tags (2)' })).toHaveAttribute('aria-expanded', 'false');
    expect(screen.getByRole('button', { name: 'Users (0)' })).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByText('Media Items')).not.toBeInTheDocument();

    await user.click(overviewToggle);
    expect(overviewToggle).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByText('Media Items')).toBeInTheDocument();

    unmount();

    render(
      <I18nProvider>
        <AdminPage
          userDetails={{
            id: 'admin-1',
            name: 'boss',
            role: 'ADMIN',
            queryFlavor: 'NETFLIX_AND_CHILL',
            unseenLastGeneratedPrompt: null,
            seenItems: [],
          }}
          authLoading={false}
          onBackToApp={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    expect(await screen.findByRole('button', { name: 'System Overview' })).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByText('Media Items')).toBeInTheDocument();
  });
});
