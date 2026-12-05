import { describe, expect, it } from 'vitest';
import {
  formatCountryName,
  formatLanguageName,
  formatRuntime,
  formatVotes,
  sanitizeExternalUrl,
} from '../formatters';

describe('formatters', () => {
  it('formats runtimes under and over an hour', () => {
    expect(formatRuntime(45)).toBe('45m');
    expect(formatRuntime(120)).toBe('2h');
    expect(formatRuntime(135)).toBe('2h 15m');
  });

  it('formats vote counts concisely across magnitude thresholds', () => {
    expect(formatVotes(850)).toBe('850');
    expect(formatVotes(12_500)).toBe('12.5k');
    expect(formatVotes(250_000)).toBe('250k');
    expect(formatVotes(1_500_000)).toBe('1.5M');
  });

  it('sanitizes external URLs to http/https only', () => {
    expect(sanitizeExternalUrl('https://www.imdb.com/title/tt0133093/')).toBe(
      'https://www.imdb.com/title/tt0133093/',
    );
    expect(sanitizeExternalUrl('  http://example.com/movie  ')).toBe(
      'http://example.com/movie',
    );
    expect(sanitizeExternalUrl('javascript:alert(1)')).toBeNull();
    expect(sanitizeExternalUrl('data:text/html,<script>alert(1)</script>')).toBeNull();
    expect(sanitizeExternalUrl('not a url')).toBeNull();
    expect(sanitizeExternalUrl(null)).toBeNull();
    expect(sanitizeExternalUrl('')).toBeNull();
  });

  it('resolves ISO country and language display names with safe fallback', () => {
    expect(formatCountryName('US', 'en')).toBe('United States');
    expect(formatCountryName('es', 'ca')).toBe('Espanya');
    expect(formatCountryName('INVALID', 'en')).toBeNull();
    expect(formatCountryName(null, 'en')).toBeNull();

    expect(formatLanguageName('en', 'en')).toBe('English');
    expect(formatLanguageName('ja', 'ca')).toBe('japonès');
    expect(formatLanguageName('123', 'en')).toBeNull();
    expect(formatLanguageName(undefined, 'en')).toBeNull();
  });
});
