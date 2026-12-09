import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import { EMPTY_FILTER } from '../../utils/constants';
import { FilterPanel } from '../FilterPanel';

describe('FilterPanel modal', () => {
  it('opens Filters in a glowing neon modal with Back arrow, matching count, Reset, and Done', () => {
    const onReset = vi.fn();
    render(
      <I18nProvider>
        <FilterPanel
          metadata={{ genres: ['Drama'], mediaTypes: ['Movie'], minYear: 1970 }}
          filter={{ ...EMPTY_FILTER, minRating: '7.5' }}
          flavor="NETFLIX_AND_CHILL"
          candidateCount={42}
          onChange={vi.fn()}
          onReset={onReset}
        />
      </I18nProvider>,
    );

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^filters/i }));

    const dialog = screen.getByRole('dialog');
    expect(dialog).toBeInTheDocument();
    expect(dialog.querySelector('.neo-panel-purple')).toBeInTheDocument();
    expect(screen.getByText('42 matching')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Back' })).toHaveClass('sm:hidden');
    expect(screen.getByRole('button', { name: 'Close' })).toHaveClass('hidden', 'sm:inline-flex');

    fireEvent.click(screen.getByRole('button', { name: 'Done' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^filters/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Back' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
