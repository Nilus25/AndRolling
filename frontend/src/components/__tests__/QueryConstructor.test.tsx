import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import type { FilterMetadata, QueryFlavor } from '../../types/api';
import { QueryConstructor } from '../QueryConstructor';

const METADATA: FilterMetadata = {
  genres: ['Drama', 'Horror', 'Sci-Fi'],
  mediaTypes: ['Movie', 'TV Series'],
  minYear: 1920,
  originCountries: ['ES', 'US'],
  originalLanguages: ['en', 'ja'],
  certifications: ['PG-13', 'R'],
  seriesStatuses: ['Ended'],
};

function ControlledHarness({
  initialQuery = '',
  flavor = 'NETFLIX_AND_CHILL',
  isGuest = false,
}: {
  initialQuery?: string;
  flavor?: QueryFlavor;
  isGuest?: boolean;
}) {
  const [query, setQuery] = useState(initialQuery);
  return (
    <I18nProvider>
      <QueryConstructor
        query={query}
        metadata={METADATA}
        flavor={flavor}
        isGuest={isGuest}
        onChange={setQuery}
      />
    </I18nProvider>
  );
}

describe('QueryConstructor', () => {
  it('shows raw text input, independent chips, and error snippet highlighting', () => {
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
    expect(screen.getByRole('alert')).toHaveTextContent('Unexpected "OR"');
    expect(screen.getByText('Issue near:')).toBeInTheDocument();

    fireEvent.change(rawInput, { target: { value: 'Horror AND Drama' } });
    expect(onChange).toHaveBeenCalledWith('Horror AND Drama');
  });

  it('inserts flavored operators at caret and wraps selected text in parentheses', () => {
    render(<ControlledHarness initialQuery="Horror OR Drama" flavor="MOVIE_GEEK" />);

    fireEvent.click(screen.getByRole('button', { name: /Query Constructor/i }));
    const rawInput = screen.getByLabelText('Raw boolean filter query') as HTMLTextAreaElement;

    rawInput.setSelectionRange(0, 15);
    fireEvent.select(rawInput);
    fireEvent.click(screen.getByRole('button', { name: 'Wrap selection in ( )' }));
    expect(rawInput).toHaveValue('(Horror OR Drama)');

    rawInput.setSelectionRange(17, 17);
    fireEvent.select(rawInput);
    fireEvent.click(screen.getByRole('button', { name: '&&' }));
    expect(rawInput).toHaveValue('(Horror OR Drama) &&');
  });

  it('supports keyboard autocomplete and hides personal flags in Guest Mode', () => {
    render(
      <I18nProvider>
        <QueryConstructor
          query=""
          metadata={METADATA}
          flavor="NETFLIX_AND_CHILL"
          isGuest
          onChange={vi.fn()}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: /Query Constructor/i }));
    expect(screen.queryByRole('button', { name: 'unseen' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'started' })).not.toBeInTheDocument();

    cleanup();
    render(<ControlledHarness initialQuery="" flavor="NETFLIX_AND_CHILL" isGuest={false} />);
    fireEvent.click(screen.getByRole('button', { name: /Query Constructor/i }));
    const rawInput = screen.getByLabelText('Raw boolean filter query') as HTMLTextAreaElement;

    fireEvent.change(rawInput, { target: { value: 'dir', selectionStart: 3, selectionEnd: 3 } });
    const listbox = screen.getByRole('listbox', { name: 'Query suggestions' });
    expect(listbox).toBeInTheDocument();

    fireEvent.keyDown(rawInput, { key: 'Tab' });
    expect(rawInput).toHaveValue('director:');

    fireEvent.change(rawInput, { target: { value: 'im', selectionStart: 2, selectionEnd: 2 } });
    expect(screen.getByRole('listbox', { name: 'Query suggestions' })).toBeInTheDocument();
    fireEvent.keyDown(rawInput, { key: 'Escape' });
    expect(screen.queryByRole('listbox', { name: 'Query suggestions' })).not.toBeInTheDocument();
  });

  it('allows clicking chips to toggle AND/OR, flip flags, and edit comparisons inline', () => {
    render(<ControlledHarness initialQuery="Horror AND unseen AND imdb >= 8" />);

    fireEvent.click(screen.getByRole('button', { name: /Query Constructor/i }));
    const rawInput = screen.getByLabelText('Raw boolean filter query');

    fireEvent.click(screen.getAllByTitle('Click to switch between AND and OR')[0]);
    expect(rawInput).toHaveValue('Horror OR unseen AND imdb >= 8');

    fireEvent.click(screen.getByTitle('Click to flip this condition'));
    expect(rawInput).toHaveValue('Horror OR seen AND imdb >= 8');

    fireEvent.click(screen.getByRole('button', { name: 'imdb >= 8' }));
    const valueInput = screen.getByLabelText('Value');
    fireEvent.change(valueInput, { target: { value: '8.5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Apply' }));

    expect(rawInput).toHaveValue('Horror OR seen AND imdb >= 8.5');
  });
});
