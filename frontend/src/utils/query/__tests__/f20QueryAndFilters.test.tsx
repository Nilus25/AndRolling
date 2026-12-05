import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { FilterPanel } from '../../../components/FilterPanel';
import { WatchlistRow } from '../../../components/WatchlistRow';
import { I18nProvider } from '../../../i18n';
import type { FilterMetadata, FilterState, MediaItemResponse } from '../../../types/api';
import { EMPTY_FILTER } from '../../constants';
import { parseQueryChips, toPlainEnglishPreview, validateQuerySyntax } from '../index';

const METADATA: FilterMetadata = {
  genres: ['Drama', 'Horror', 'Sci-Fi'],
  mediaTypes: ['Movie', 'TV Series'],
  minYear: 1920,
  originCountries: ['ES', 'US'],
  originalLanguages: ['en', 'es'],
  certifications: ['PG-13', 'R'],
  seriesStatuses: ['Ended', 'Returning Series'],
};

const SAMPLE_ITEM: MediaItemResponse = {
  id: '00000000-0000-0000-0000-000000000001',
  imdbId: 'tt0081505',
  title: 'The Shining',
  originalTitle: 'The Shining',
  director: 'Stanley Kubrick',
  releaseYear: 1980,
  rating: 8.4,
  runtimeMinutes: 146,
  numVotes: 1100000,
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt0081505/',
  genres: ['Horror', 'Drama'],
};

describe('F-20 query syntax and metadata/subscription UI', () => {
  it('validates unprefixed unified keywords and new catalog/subscription query fields', () => {
    expect(validateQuerySyntax('Horror AND "stanley kubrick"', METADATA)).toEqual({
      valid: true,
      error: null,
    });
    expect(validateQuerySyntax('imdb >= 8 AND rt >= 85 AND seasons <= 3', METADATA)).toEqual({
      valid: true,
      error: null,
    });
    expect(validateQuerySyntax('cert:Unrated AND no_sequels AND subscriptions', METADATA)).toEqual({
      valid: true,
      error: null,
    });

    const chips = parseQueryChips('Horror AND "stanley kubrick" AND no_sequels', METADATA);
    expect(chips.map((c) => c.kind)).toEqual(['genre', 'operator', 'text', 'operator', 'sequel']);
    expect(toPlainEnglishPreview('stanley kubrick', METADATA)).toContain('matches "stanley kubrick"');
  });

  it('renders No sequels (default ON), My subscriptions, and collapsible Catalog & metadata drawer', () => {
    const onChange = vi.fn<(next: FilterState) => void>();
    render(
      <I18nProvider>
        <FilterPanel
          metadata={METADATA}
          filter={EMPTY_FILTER}
          flavor="NETFLIX_AND_CHILL"
          isGuest
          effectiveWatchRegion="ES"
          subscriptionCount={1}
          onChange={onChange}
          onReset={vi.fn()}
        />
      </I18nProvider>,
    );

    expect(screen.queryByRole('button', { name: /No sequels/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /My subscriptions/i })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Filters/i }));
    const noSequelsBtn = screen.getByRole('button', { name: /No sequels/i });
    expect(noSequelsBtn).toHaveAttribute('aria-pressed', 'true');

    const mySubsBtn = screen.getByRole('button', { name: /My subscriptions/i });
    expect(mySubsBtn).toHaveAttribute('aria-pressed', 'false');
    fireEvent.click(mySubsBtn);
    expect(onChange).toHaveBeenCalledWith(expect.objectContaining({ onlyOnMySubscriptions: true }));

    const catalogBtn = screen.getByRole('button', { name: /Catalog & metadata/i });
    expect(catalogBtn).toHaveAttribute('aria-expanded', 'false');
    fireEvent.click(catalogBtn);
    const esBtn = screen.getByRole('button', { name: 'ES' });
    expect(esBtn).toBeInTheDocument();
    expect(esBtn.parentElement).toHaveClass('scrollbar-none');
    expect(screen.getByRole('button', { name: 'Unrated' })).toBeInTheDocument();
  });

  it('renders matched provider and monetization badges on WatchlistRow', () => {
    render(
      <I18nProvider>
        <WatchlistRow
          item={SAMPLE_ITEM}
          seen={false}
          isGuest
          matchedOffers={[
            { providerId: 8, providerName: 'Netflix', logoPath: null, monetizationType: 'FLATRATE', regionCode: 'ES' },
            { providerId: 119, providerName: 'Amazon Prime Video', logoPath: null, monetizationType: 'RENT', regionCode: 'US' },
          ]}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    expect(screen.getByText('Netflix')).toBeInTheDocument();
    expect(screen.getByText(/ES/)).toBeInTheDocument();
    expect(screen.getByText(/Stream/)).toBeInTheDocument();
    expect(screen.getByText('Amazon Prime Video')).toBeInTheDocument();
    expect(screen.getByText(/US/)).toBeInTheDocument();
    expect(screen.getByText(/Rent/)).toBeInTheDocument();
  });
});
