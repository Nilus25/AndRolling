import { describe, expect, it } from 'vitest';
import type { FilterMetadata } from '../../../types/api';
import {
  chipsToPlainEnglishPreview,
  chipsToQuery,
  cleanAdjacentOperators,
  formatQueryInFlavor,
  getQueryAutocompleteSuggestions,
  insertClauseAtSelection,
  insertTokenAtSelection,
  parseQueryChips,
  toPlainEnglishPreview,
  toggleBooleanChip,
  toggleOperatorChip,
  toggleTermInQuery,
  updateChipRaw,
  validateQuerySyntax,
  validateQuerySyntaxDetailed,
} from '../index';

const METADATA: FilterMetadata = {
  genres: ['Action', 'Comedy', 'Drama', 'Horror', 'Sci-Fi'],
  mediaTypes: ['Movie', 'TV Series'],
  minYear: 1920,
  originCountries: ['ES', 'US', 'JP'],
  originalLanguages: ['en', 'ca', 'ja'],
  certifications: ['PG-13', 'R'],
  seriesStatuses: ['Ended', 'Returning Series'],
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

  it('supports hyphenated numeric/text field aliases matching Java parser', () => {
    expect(validateQuerySyntax('imdb-rating >= 8 AND app-rating >= 7.5', METADATA).valid).toBe(true);
    const chips = parseQueryChips('imdb-rating >= 8', METADATA);
    expect(chips).toHaveLength(1);
    expect(chips[0]).toMatchObject({ kind: 'comparison', raw: 'imdb-rating >= 8' });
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

  it('validates syntax rules strictly and reports exact offending spans', () => {
    expect(validateQuerySyntax('(Action AND NOT Comedy) OR rating >= 8.0', METADATA).valid).toBe(true);
    expect(validateQuerySyntax('AND Action', METADATA).valid).toBe(false);
    expect(validateQuerySyntax('Action NOT', METADATA).valid).toBe(false);
    expect(validateQuerySyntax('()', METADATA).valid).toBe(false);
    expect(validateQuerySyntax('"unclosed', METADATA).valid).toBe(false);
    expect(validateQuerySyntax('rating >=', METADATA).valid).toBe(false);

    const dupOp = validateQuerySyntaxDetailed('Horror AND OR Drama', METADATA, 'en');
    expect(dupOp).toMatchObject({
      valid: false,
      errorCode: 'UNEXPECTED_TOKEN',
      errorStart: 11,
      errorEnd: 13,
    });

    const missingParen = validateQuerySyntaxDetailed('(Horror AND Drama', METADATA, 'ca');
    expect(missingParen.valid).toBe(false);
    expect(missingParen.errorCode).toBe('MISSING_RPAREN');
    expect(missingParen.errorStart).toBe(0);
    expect(missingParen.error).toContain('parèntesi');
  });

  it('formats natural EN and CA previews with localized genres, types, countries, and languages', () => {
    const preview = toPlainEnglishPreview(
      'WITHOUT Horror AND rating <> 5 AND numvotes >= 1000',
      METADATA,
    );
    expect(preview).toContain('Not Horror');
    expect(preview).toContain('rating not 5');
    expect(preview).toMatch(/1[.,]?000\+ votes/);

    const chips = parseQueryChips('NOT Drama AND unseen', METADATA);
    expect(chipsToPlainEnglishPreview(chips)).toBe('Not Drama and unseen');

    const enPreview = toPlainEnglishPreview(
      'Movie AND Sci-Fi AND director:"Nolan" AND imdb >= 8 AND runtime <= 110 AND country:ES AND lang:ja AND no_sequels',
      METADATA,
      'en',
    );
    expect(enPreview).toContain('Movies');
    expect(enPreview).toContain('Sci-Fi');
    expect(enPreview).toContain('directed by Nolan');
    expect(enPreview).toContain('IMDb 8+');
    expect(enPreview).toContain('up to 110 min');
    expect(enPreview).toContain('from Spain');
    expect(enPreview).toContain('in Japanese');
    expect(enPreview).toContain('excluding sequels');

    const caPreview = toPlainEnglishPreview(
      'Movie AND Sci-Fi AND director:"Nolan" AND imdb >= 8 AND runtime <= 110 AND country:ES AND lang:ja AND no_sequels',
      METADATA,
      'ca',
    );
    expect(caPreview).toContain('Pel·lícules');
    expect(caPreview).toContain('ciència-ficció');
    expect(caPreview).toContain('dirigides per Nolan');
    expect(caPreview).toContain('IMDb 8+');
    expect(caPreview).toContain('de màxim 110 min');
    expect(caPreview).toContain('d’Espanya');
    expect(caPreview).toContain('en japonès');
    expect(caPreview).toContain('sense seqüeles');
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

  it('rewrites operators across flavors without altering quoted strings', () => {
    const canonical = 'Drama AND NOT "AND OR NOT" OR Comedy';
    expect(formatQueryInFlavor(canonical, 'MOVIE_GEEK')).toBe('Drama && ! "AND OR NOT" || Comedy');
    expect(formatQueryInFlavor(canonical, 'CINEPHILE')).toBe('Drama \u2227 \u00AC "AND OR NOT" \u2228 Comedy');
    expect(formatQueryInFlavor(canonical, 'VO_ENTHUSIAST')).toBe(
      'Drama and without "AND OR NOT" or Comedy',
    );
  });

  it('inserts tokens at caret and wraps selected text cleanly', () => {
    const inserted = insertTokenAtSelection('Horror Drama', 6, 6, 'OR', 'MOVIE_GEEK');
    expect(inserted.nextQuery).toBe('Horror || Drama');

    const wrapped = insertTokenAtSelection('Horror OR Drama AND unseen', 0, 15, '(', 'NETFLIX_AND_CHILL');
    expect(wrapped.nextQuery).toBe('(Horror OR Drama) AND unseen');

    const clauseInserted = insertClauseAtSelection('Horror Drama', 6, 6, 'imdb >= 8', 'VO_ENTHUSIAST', 'AND');
    expect(clauseInserted.nextQuery).toBe('Horror and imdb >= 8 and Drama');
  });

  it('toggles operator/boolean chips and updates chip values in flavor', () => {
    const chips = parseQueryChips('Horror AND unseen AND imdb >= 8', METADATA);
    const flippedOp = toggleOperatorChip(chips, 1);
    expect(chipsToQuery(flippedOp, 'MOVIE_GEEK')).toBe('Horror || unseen && imdb >= 8');

    const flippedFlag = toggleBooleanChip(flippedOp, 2);
    expect(chipsToQuery(flippedFlag, 'NETFLIX_AND_CHILL')).toBe('Horror OR seen AND imdb >= 8');

    const edited = updateChipRaw(flippedFlag, 4, 'imdb >= 8.5');
    expect(chipsToQuery(edited, 'NETFLIX_AND_CHILL')).toBe('Horror OR seen AND imdb >= 8.5');
  });

  it('provides contextual autocomplete and respects Guest Mode restrictions', () => {
    const genreSuggestions = getQueryAutocompleteSuggestions({
      query: 'genre:sci',
      cursor: 9,
      metadata: METADATA,
      flavor: 'NETFLIX_AND_CHILL',
      locale: 'ca',
      isGuest: false,
    });
    expect(genreSuggestions[0]).toMatchObject({
      label: 'Sci-Fi',
      description: 'Ciència-ficció',
      insertText: 'Sci-Fi',
    });

    const countrySuggestions = getQueryAutocompleteSuggestions({
      query: 'country:es',
      cursor: 10,
      metadata: METADATA,
      flavor: 'NETFLIX_AND_CHILL',
      locale: 'en',
    });
    expect(countrySuggestions[0]).toMatchObject({
      label: 'ES',
      description: 'Spain',
    });

    const authSeen = getQueryAutocompleteSuggestions({
      query: 'uns',
      cursor: 3,
      metadata: METADATA,
      flavor: 'NETFLIX_AND_CHILL',
      locale: 'en',
      isGuest: false,
    });
    expect(authSeen.some((s) => s.label === 'unseen')).toBe(true);

    const guestSeen = getQueryAutocompleteSuggestions({
      query: 'uns',
      cursor: 3,
      metadata: METADATA,
      flavor: 'NETFLIX_AND_CHILL',
      locale: 'en',
      isGuest: true,
    });
    expect(guestSeen.some((s) => s.label === 'unseen')).toBe(false);

    const tagSuggestions = getQueryAutocompleteSuggestions({
      query: 'tag:cyb',
      cursor: 7,
      metadata: { ...METADATA, popularTags: ['cyberpunk', 'slow-burn'] },
      flavor: 'NETFLIX_AND_CHILL',
      locale: 'en',
      isGuest: true,
    });
    expect(tagSuggestions[0]).toMatchObject({
      category: 'tag',
      label: 'cyberpunk',
      insertText: 'cyberpunk',
    });
  });

  it('supports unary minus, list: predicates, hyphenated preservation, autocomplete, and EN/CA phrasing', () => {
    expect(validateQuerySyntax('list:"Weekend Watch" AND -list:watched AND Sci-Fi AND cert:PG-13 AND -Horror', METADATA).valid).toBe(true);
    const chips = parseQueryChips('-list:"Weekend Watch" AND in_list:in-progress', METADATA);
    expect(chips.map((c) => [c.kind, c.raw])).toEqual([
      ['not', 'NOT'],
      ['text', 'list:"Weekend Watch"'],
      ['operator', 'AND'],
      ['text', 'in_list:in-progress'],
    ]);

    const enPreview = toPlainEnglishPreview('list:"Weekend Watch" AND -list:Horror', METADATA, 'en');
    expect(enPreview).toContain('In list "Weekend Watch"');
    expect(enPreview).toContain('not in list "Horror"');

    const caPreview = toPlainEnglishPreview('list:"Weekend Watch" AND -list:Horror', METADATA, 'ca');
    expect(caPreview).toContain('A la llista "Weekend Watch"');
    expect(caPreview).toContain('fora de la llista "Horror"');

    const availableWatchlists = [
      { id: 'w-1', name: 'Weekend Watch', ownerName: 'You' },
      { id: 'w-2', name: 'All-Timer Movies', ownerName: 'AndRolling' },
    ];
    const authListSuggestions = getQueryAutocompleteSuggestions({
      query: '-list:w',
      cursor: 7,
      metadata: METADATA,
      flavor: 'NETFLIX_AND_CHILL',
      locale: 'en',
      isGuest: false,
      availableWatchlists,
    });
    expect(authListSuggestions.some((s) => s.label === 'Weekend Watch' && s.insertText === '"Weekend Watch"')).toBe(true);
    expect(authListSuggestions.some((s) => s.label === 'watched')).toBe(true);

    const guestListSuggestions = getQueryAutocompleteSuggestions({
      query: 'list:w',
      cursor: 6,
      metadata: METADATA,
      flavor: 'NETFLIX_AND_CHILL',
      locale: 'en',
      isGuest: true,
      availableWatchlists,
    });
    expect(guestListSuggestions.some((s) => s.label === 'Weekend Watch')).toBe(true);
    expect(guestListSuggestions.some((s) => s.label === 'watched')).toBe(false);
  });
});
