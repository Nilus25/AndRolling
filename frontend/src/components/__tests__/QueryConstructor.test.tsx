import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import type { FilterMetadata } from '../../types/api';
import { QueryConstructor } from '../QueryConstructor';

const METADATA: FilterMetadata = {
  genres: ['Drama', 'Horror', 'Sci-Fi'],
  mediaTypes: ['Movie', 'TV Series'],
  minYear: 1920,
};

describe('QueryConstructor', () => {
  it('shows raw text input and independent chips simultaneously with explained keywords', () => {
    const onChange = vi.fn();
    render(
      <I18nProvider>
        <QueryConstructor
          query="Horror AND OR Drama"
          metadata={METADATA}
          flavor="NETFLIX_AND_CHILL"
          onChange={onChange}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: /Query Constructor/i }));

    const rawInput = screen.getByLabelText('Raw boolean filter query');
    expect(rawInput).toHaveValue('Horror AND OR Drama');

    expect(screen.getByRole('button', { name: 'Remove Horror' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Remove AND' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Remove OR' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Remove Drama' })).toBeInTheDocument();

    expect(screen.getByRole('option', { name: 'imdb · IMDb (0-10)' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'director: · Director' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'no_sequels' })).toHaveAttribute(
      'title',
      'Exclude sequels and follow-up installments',
    );

    fireEvent.change(rawInput, { target: { value: 'Horror AND Drama' } });
    expect(onChange).toHaveBeenCalledWith('Horror AND Drama');
  });
});
