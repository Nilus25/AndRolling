import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n/I18nContext';
import type { TitleTagResponse } from '../../types/api';
import { TitleTagsSection } from '../TitleTagsSection';

const SAMPLE_TAGS: TitleTagResponse[] = [
  { slug: 'cyberpunk', label: 'cyberpunk', source: 'SYSTEM', voteScore: 3, userVote: 0, hidden: false },
  { slug: 'slow-burn', label: 'Slow Burn', source: 'USER', voteScore: 1, userVote: 1, hidden: false },
  { slug: 'noisy-tag', label: 'noisy tag', source: 'SYSTEM', voteScore: -1, userVote: -1, hidden: true },
];

function createMockApi(overrides: Partial<ApiClient> = {}): ApiClient {
  return {
    searchCommunityTags: vi.fn().mockResolvedValue([
      { slug: 'neo-noir', label: 'Neo-Noir', source: 'USER', curated: false, usageCount: 4 },
      { slug: 'cyberpunk', label: 'cyberpunk', source: 'SYSTEM', curated: false, usageCount: 12 },
    ]),
    attachTitleTag: vi.fn().mockResolvedValue({
      tag: { slug: 'neo-noir', label: 'Neo-Noir', source: 'USER', voteScore: 1, userVote: 1, hidden: false },
      tags: [
        ...SAMPLE_TAGS,
        { slug: 'neo-noir', label: 'Neo-Noir', source: 'USER', voteScore: 1, userVote: 1, hidden: false },
      ],
    }),
    voteTitleTag: vi.fn().mockResolvedValue({
      slug: 'cyberpunk',
      voteScore: 4,
      userVote: 1,
      removed: false,
      hidden: false,
      tags: [
        { slug: 'cyberpunk', label: 'cyberpunk', source: 'SYSTEM', voteScore: 4, userVote: 1, hidden: false },
        SAMPLE_TAGS[1],
        SAMPLE_TAGS[2],
      ],
    }),
    ...overrides,
  } as unknown as ApiClient;
}

describe('TitleTagsSection', () => {
  it('preserves 1-click tag search on label click and upvotes on arrow click', async () => {
    const user = userEvent.setup();
    const onBrowseTag = vi.fn();
    const apiClient = createMockApi();

    render(
      <I18nProvider>
        <TitleTagsSection
          mediaId="media-1"
          tags={SAMPLE_TAGS}
          isGuest={false}
          onBrowseTag={onBrowseTag}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    await user.click(screen.getByRole('button', { name: 'Cyberpunk' }));
    expect(onBrowseTag).toHaveBeenCalledWith('cyberpunk');

    const upvoteBtn = screen.getByRole('button', { name: 'Upvote tag Cyberpunk' });
    await user.click(upvoteBtn);

    expect(apiClient.voteTitleTag).toHaveBeenCalledWith('media-1', 'cyberpunk', 1);
    await waitFor(() => {
      expect(screen.getByTestId('title-tag-score-cyberpunk')).toHaveTextContent('+4');
    });
  });

  it('rolls back optimistic vote update when API fails', async () => {
    const user = userEvent.setup();
    const apiClient = createMockApi({
      voteTitleTag: vi.fn().mockRejectedValue(new Error('Rate limit exceeded')),
    });

    render(
      <I18nProvider>
        <TitleTagsSection
          mediaId="media-1"
          tags={SAMPLE_TAGS}
          isGuest={false}
          onBrowseTag={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    await user.click(screen.getByRole('button', { name: 'Upvote tag Cyberpunk' }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Rate limit exceeded');
    });
    expect(screen.getByTestId('title-tag-score-cyberpunk')).toHaveTextContent('+3');
  });

  it('supports adding existing autocomplete tag and creating custom USER tag', async () => {
    const user = userEvent.setup();
    const apiClient = createMockApi();

    render(
      <I18nProvider>
        <TitleTagsSection
          mediaId="media-1"
          tags={SAMPLE_TAGS}
          isGuest={false}
          onBrowseTag={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    await user.click(screen.getByRole('button', { name: 'Add tag' }));
    await screen.findByRole('button', { name: /Neo-Noir/ });
    await user.click(screen.getByRole('button', { name: /Neo-Noir/ }));

    expect(apiClient.attachTitleTag).toHaveBeenCalledWith('media-1', { slug: 'neo-noir' });
    await screen.findByTestId('title-tag-chip-neo-noir');

    const input = screen.getByLabelText('Search or create a mood or trope tag...');
    await user.type(input, 'Rainy Vibe');
    const createBtn = await screen.findByRole('button', { name: /Create "Rainy Vibe"/ });
    await user.click(createBtn);

    expect(apiClient.attachTitleTag).toHaveBeenCalledWith('media-1', { label: 'Rainy Vibe' });
  });

  it('keeps hidden downvoted tags collapsed until toggled and renders read-only for guests', async () => {
    const user = userEvent.setup();
    const apiClient = createMockApi();

    const { rerender } = render(
      <I18nProvider>
        <TitleTagsSection
          mediaId="media-1"
          tags={SAMPLE_TAGS}
          isGuest={false}
          onBrowseTag={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    expect(screen.queryByTestId('title-tag-chip-noisy-tag')).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Show 1 hidden' }));
    expect(screen.getByTestId('title-tag-chip-noisy-tag')).toBeInTheDocument();

    rerender(
      <I18nProvider>
        <TitleTagsSection
          mediaId="media-1"
          tags={SAMPLE_TAGS}
          isGuest={true}
          onBrowseTag={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    expect(screen.queryByRole('button', { name: 'Add tag' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Upvote tag/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Show 1 hidden' })).not.toBeInTheDocument();
  });
});
