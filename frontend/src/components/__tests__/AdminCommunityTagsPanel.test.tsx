import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { AdminCommunityTagsPanel } from '../AdminCommunityTagsPanel';

function createMockClient(): ApiClient {
  return {
    listAdminCommunityTags: vi.fn().mockResolvedValue({
      tags: [
        {
          slug: 'slow-burn',
          label: 'Slow Burn',
          source: 'USER',
          curated: false,
          blocked: false,
          createdByUsername: 'alice',
          titleCount: 2,
          totalVoteScore: 5,
          negativeTitleCount: 0,
          watchlistCount: 0,
        },
      ],
      totalTags: 1,
      assignments: [
        {
          mediaId: 'media-1',
          mediaTitle: 'Blade Runner',
          mediaReleaseYear: 1982,
          tagSlug: 'slow-burn',
          tagLabel: 'Slow Burn',
          tagSource: 'USER',
          addedBy: 'USER',
          voteScore: -2,
        },
      ],
      totalAssignments: 1,
    }),
    searchCommunityTags: vi.fn().mockResolvedValue([
      { slug: 'atmospheric', label: 'Atmospheric', source: 'SYSTEM', curated: false, usageCount: 9 },
    ]),
    setAdminTagBlocked: vi.fn().mockResolvedValue({ slug: 'slow-burn', label: 'Slow Burn', curated: false }),
    deleteAdminCommunityTag: vi.fn().mockResolvedValue(undefined),
    mergeAdminCommunityTags: vi.fn().mockResolvedValue({
      sourceSlug: 'slow-burn',
      targetSlug: 'atmospheric',
      movedTitleLinks: 2,
      movedVotes: 4,
      movedWatchlistLinks: 0,
    }),
    unlinkAdminTitleTag: vi.fn().mockResolvedValue(undefined),
  } as unknown as ApiClient;
}

describe('AdminCommunityTagsPanel', () => {
  it('supports blocking, merging, and unlinking title tag assignments', async () => {
    const user = userEvent.setup();
    const apiClient = createMockClient();
    const onNotice = vi.fn();
    const onError = vi.fn();
    vi.spyOn(window, 'confirm').mockReturnValue(true);

    render(
      <AdminCommunityTagsPanel
        apiClient={apiClient}
        onNotice={onNotice}
        onError={onError}
      />,
    );

    await screen.findByText('Slow Burn');
    await user.click(screen.getByRole('button', { name: 'Block' }));
    await waitFor(() => {
      expect(apiClient.setAdminTagBlocked).toHaveBeenCalledWith('slow-burn', true);
    });

    await user.click(screen.getByRole('button', { name: 'Merge' }));
    const mergeInput = screen.getByLabelText('Merge slow-burn into target slug');
    await user.type(mergeInput, 'atmospheric');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    await waitFor(() => {
      expect(apiClient.mergeAdminCommunityTags).toHaveBeenCalledWith('slow-burn', 'atmospheric');
    });

    await user.click(screen.getByRole('button', { name: 'Title links (1)' }));
    await screen.findByText('Blade Runner (1982)');
    await user.click(screen.getByRole('button', { name: 'Unlink' }));
    await waitFor(() => {
      expect(apiClient.unlinkAdminTitleTag).toHaveBeenCalledWith('media-1', 'slow-burn');
    });
  });
});
