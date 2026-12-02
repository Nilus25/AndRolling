import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { I18nProvider, parseLocale, useI18n, withLangParam } from '../index';
import { CA_TRANSLATIONS } from '../ca';
import { EN_TRANSLATIONS } from '../en';
import { LocaleSwitcher } from '../../components/ui/LocaleSwitcher';

function Probe() {
  const { locale, t, translateGenre, translateWatchlistName, formatNumber } = useI18n();
  return (
    <div>
      <span data-testid="locale">{locale}</span>
      <span data-testid="tagline">{t('app.tagline')}</span>
      <span data-testid="genre">{translateGenre('Sci-Fi')}</span>
      <span data-testid="official-wl">{translateWatchlistName('All-Timer Movies', true)}</span>
      <span data-testid="custom-wl">{translateWatchlistName('All-Timer Movies', false)}</span>
      <span data-testid="num">{formatNumber(1234)}</span>
    </div>
  );
}

describe('i18n core', () => {
  it('validates locales with a strict en | ca allowlist', () => {
    expect(parseLocale('en')).toBe('en');
    expect(parseLocale('CA')).toBe('ca');
    expect(parseLocale('fr')).toBeNull();
    expect(parseLocale('')).toBeNull();
    expect(parseLocale(null)).toBeNull();
  });

  it('preserves internal route query params with withLangParam', () => {
    expect(withLangParam('/how-to-export-imdb-watchlist', 'ca')).toBe(
      '/how-to-export-imdb-watchlist?lang=ca',
    );
    expect(withLangParam('/guide?tab=1#step2', 'en')).toBe('/guide?tab=1&lang=en#step2');
  });

  it('has 100% key parity between EN and CA dictionaries', () => {
    expect(Object.keys(CA_TRANSLATIONS).sort()).toEqual(Object.keys(EN_TRANSLATIONS).sort());
  });

  it('switches locale, updates <html lang>, and translates genres via LocaleSwitcher', () => {
    window.localStorage.removeItem('cr_locale');
    render(
      <I18nProvider>
        <LocaleSwitcher />
        <Probe />
      </I18nProvider>,
    );

    expect(screen.getByTestId('locale')).toHaveTextContent('en');
    expect(screen.getByTestId('genre')).toHaveTextContent('Sci-Fi');

    fireEvent.click(screen.getByRole('button', { name: 'Language' }));
    fireEvent.click(screen.getByRole('menuitemradio', { name: 'Català' }));

    expect(screen.getByTestId('locale')).toHaveTextContent('ca');
    expect(document.documentElement.lang).toBe('ca');
    expect(screen.getByTestId('genre')).toHaveTextContent('Ciència-ficció');
    expect(screen.getByTestId('official-wl')).toHaveTextContent(
      'Millors pel·lícules de tots els temps',
    );
    expect(screen.getByTestId('custom-wl')).toHaveTextContent('All-Timer Movies');
    expect(window.localStorage.getItem('cr_locale')).toBe('ca');
  });
});
