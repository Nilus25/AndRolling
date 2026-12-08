import { describe, expect, it } from 'vitest';
import type { FilterMetadata } from '../../../types/api';
import {
  chipsToPlainEnglishPreview,
  chipsToQuery,
  cleanAdjacentOperators,
  parseQueryChips,
  toPlainEnglishPreview,
  toggleTermInQuery,
  validateQuerySyntax,
} from '../index';

const METADATA: FilterMetadata = {
  genres: ['Action', 'Comedy', 'Drama', 'Horror', 'Sci-Fi'],
  mediaTypes: ['Movie', 'TV Series'],
  minYear: 1920,
};

describe('query builder & compiler parity', () => {
  it('parses WITHOUT keyword as NOT operator chip', () => {
    const chips = parseQueryChips('Action AND WITHOUT Horror', METADATA);
    expect(chips.map((c) => [c.kind, c.raw])).toEqual([
      ['genre', 'Action'],
      ['operator', 'AND'],
      ['not', 'NOT'],
      ['genre', 'Horror'],
    ]);
  });

  it('consumes unquoted multi-word genre and type phrases as a single chip', () => {
    const chips = parseQueryChips('genre:Sci Fi AND type:TV Series', METADATA);
    expect(chips).toHaveLength(3);
    expect(chips[0]).toMatchObject({ kind: 'genre', raw: 'genre:"Sci Fi"' });
    expect(chips[2]).toMatchObject({ kind: 'mediaType', raw: 'type:"TV Series"' });
  });

  it('strictly accepts only boolean true/false for seen comparator chips', () => {
    const valid = parseQueryChips('seen = true AND seen != false', METADATA);
    expect(valid.map((c) => [c.kind, c.raw])).toEqual([
      ['seen', 'seen = true'],
      ['operator', 'AND'],
      ['seen', 'seen != false'],
    ]);
    expect(validateQuerySyntax('seen = true AND seen != false', METADATA).valid).toBe(true);
    expect(validateQuerySyntax('seen = maybe', METADATA).valid).toBe(false);
  });

  it('supports started and started boolean comparators', () => {
    const valid = parseQueryChips('started AND started != false', METADATA);
    expect(valid.map((c) => [c.kind, c.raw])).toEqual([
      ['started', 'started'],
      ['operator', 'AND'],
      ['started', 'started != false'],
    ]);
    expect(validateQuerySyntax('started AND started = true', METADATA).valid).toBe(true);
    expect(validateQuerySyntax('started = maybe', METADATA).valid).toBe(false);
  });

  it('supports rated and NOT rated boolean comparators', () => {
    const valid = parseQueryChips('rated AND NOT rated AND rated != false', METADATA);
    expect(valid.map((c) => [c.kind, c.raw])).toEqual([
      ['rated', 'rated'],
      ['operator', 'AND'],
      ['not', 'NOT'],
      ['rated', 'rated'],
      ['operator', 'AND'],
      ['rated', 'rated != false'],
    ]);
    expect(validateQuerySyntax('rated AND NOT rated', METADATA).valid).toBe(true);
    expect(validateQuerySyntax('rated = maybe', METADATA).valid).toBe(false);
  });

  it('cleans dangling NOT and empty parentheses cleanly after chip removal', () => {
    const chips = parseQueryChips('(Action) AND NOT Comedy', METADATA);
    const withoutActionAndComedy = chips.filter(
      (c) => c.raw !== 'Action' && c.raw !== 'Comedy',
    );
    const cleaned = cleanAdjacentOperators(withoutActionAndComedy);
    expect(cleaned).toEqual([]);
  });

  it('preserves trailing operand when only inner unary NOT branch is removed', () => {
    const chips = parseQueryChips('Drama OR (NOT Horror)', METADATA);
    const withoutHorror = chips.filter((c) => c.raw !== 'Horror');
    const cleaned = cleanAdjacentOperators(withoutHorror);
    expect(chipsToQuery(cleaned)).toBe('Drama');
  });

  it('toggles genre chip without deleting matching text-field term of same value', () => {
    const initial = 'title:Drama AND genre:Drama';
    const next = toggleTermInQuery(initial, 'Drama', 'genre', METADATA);
    expect(next).toBe('title:Drama');
  });

  it('validates syntax rules strictly', () => {
    expect(validateQuerySyntax('(Action AND NOT Comedy) OR rating >= 8.0', METADATA).valid).toBe(true);
    expect(validateQuerySyntax('AND Action', METADATA).valid).toBe(false);
    expect(validateQuerySyntax('Action NOT', METADATA).valid).toBe(false);
    expect(validateQuerySyntax('()', METADATA).valid).toBe(false);
    expect(validateQuerySyntax('"unclosed', METADATA).valid).toBe(false);
    expect(validateQuerySyntax('rating >=', METADATA).valid).toBe(false);
  });

  it('formats plain-English previews cleanly for NOT, <>, and numvotes', () => {
    const preview = toPlainEnglishPreview(
      'WITHOUT Horror AND rating <> 5 AND numvotes >= 1000',
      METADATA,
    );
    expect(preview).toContain('not Horror');
    expect(preview).toContain('rating is not 5');
    expect(preview).toMatch(/at least 1[.,]?000 votes/);

    const chips = parseQueryChips('NOT Drama AND unseen', METADATA);
    expect(chipsToPlainEnglishPreview(chips)).toBe('Titles where not Drama and unseen');
  });

  it('keeps adjacent operators, keywords, and unrelated words as independent chips', () => {
    const adjacentOps = parseQueryChips('AND OR NOT ( )', METADATA);
    expect(adjacentOps.map((c) => `${c.kind}:${c.raw}`)).toEqual([
      'operator:AND',
      'operator:OR',
      'not:NOT',
      'paren:(',
      'paren:)',
    ]);

    const adjacentGenres = parseQueryChips('Horror Drama', METADATA);
    expect(adjacentGenres.map((c) => `${c.kind}:${c.raw}`)).toEqual([
      'genre:Horror',
      'genre:Drama',
    ]);

    const multiWordType = parseQueryChips('TV Series Drama', METADATA);
    expect(multiWordType.map((c) => `${c.kind}:${c.raw}`)).toEqual([
      'mediaType:"TV Series"',
      'genre:Drama',
    ]);

    const flags = parseQueryChips('no_sequels subscriptions unseen', METADATA);
    expect(flags.map((c) => `${c.kind}:${c.raw}`)).toEqual([
      'sequel:no_sequels',
      'subscriptions:subscriptions',
      'seen:unseen',
    ]);
  });

  it('formats spoken-language previews in English and Catalan for flags and fields', () => {
    const enPreview = toPlainEnglishPreview(
      'no_sequels AND subscriptions AND director:"Nolan" AND imdb >= 8',
      METADATA,
      'en',
    );
    expect(enPreview).toBe(
      'Titles where no sequels and on my subscriptions and director matches "Nolan" and IMDb rating is at least 8',
    );

    const caPreview = toPlainEnglishPreview(
      'no_sequels AND subscriptions AND director:"Nolan" AND imdb >= 8',
      METADATA,
      'ca',
    );
    expect(caPreview).toBe(
      'Títols on sense seqüeles i a les meves subscripcions i direcció coincideix amb "Nolan" i puntuació IMDb és com a mínim 8',
    );
  });
});
