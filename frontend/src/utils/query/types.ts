import type { QueryFlavor } from '../../types/api';

export type ChipKind =
  | 'operator'
  | 'not'
  | 'paren'
  | 'genre'
  | 'mediaType'
  | 'comparison'
  | 'text'
  | 'seen'
  | 'started'
  | 'rated'
  | 'sequel'
  | 'subscriptions'
  | 'unknown';

export interface TokenSpan {
  start: number;
  end: number;
}

export interface QueryChip {
  id: string;
  kind: ChipKind;
  raw: string;
  span?: TokenSpan;
}

export type QueryErrorCode =
  | 'MAX_LENGTH'
  | 'MAX_TOKENS'
  | 'UNTERMINATED_QUOTE'
  | 'UNEXPECTED_CHAR'
  | 'MAX_DEPTH'
  | 'MISSING_RPAREN'
  | 'MAX_PREDICATES'
  | 'EMPTY_TERM'
  | 'EXPECTED_NUMBER'
  | 'EXPECTED_TEXT'
  | 'EMPTY_VALUE'
  | 'EXPECTED_VALUE'
  | 'UNKNOWN_GENRE'
  | 'UNKNOWN_MEDIA_TYPE'
  | 'EXPECTED_BOOLEAN'
  | 'UNEXPECTED_TOKEN'
  | 'UNEXPECTED_END';

export interface QueryValidationResult {
  valid: boolean;
  error: string | null;
}

export interface QueryValidationDetail extends QueryValidationResult {
  errorCode?: QueryErrorCode;
  errorStart?: number;
  errorEnd?: number;
}

export type RawTokenType =
  | 'LPAREN'
  | 'RPAREN'
  | 'AND'
  | 'OR'
  | 'NOT'
  | 'COMP'
  | 'COLON'
  | 'NUMBER'
  | 'STRING'
  | 'WORD'
  | 'EOF';

export interface RawToken {
  type: RawTokenType;
  text: string;
  raw: string;
  position: number;
  end: number;
}

export interface FlavorDescriptor {
  id: QueryFlavor;
  name: string;
  tagline: string;
  andLabel: string;
  orLabel: string;
  notLabel: string;
}

export type QueryAutocompleteCategory =
  | 'operator'
  | 'numericField'
  | 'textField'
  | 'flag'
  | 'genre'
  | 'mediaType'
  | 'country'
  | 'language'
  | 'certification'
  | 'status';

export interface QueryAutocompleteSuggestion {
  id: string;
  category: QueryAutocompleteCategory;
  label: string;
  description: string;
  insertText: string;
  replaceStart: number;
  replaceEnd: number;
  cursorOffset?: number;
}

export const MAX_QUERY_LENGTH = 1000;
export const MAX_QUERY_TOKENS = 100;
export const MAX_QUERY_DEPTH = 10;
export const MAX_QUERY_PREDICATES = 50;

export const NUMERIC_FIELDS = new Set([
  'rating',
  'imdb',
  'imdb_rating',
  'imdbrating',
  'tmdb',
  'tmdb_rating',
  'tmdbrating',
  'rt',
  'rt_score',
  'rotten',
  'rotten_tomatoes',
  'mc',
  'mc_score',
  'metacritic',
  'app',
  'app_rating',
  'apprating',
  'androlling',
  'popularity',
  'pop',
  'year',
  'release_year',
  'releaseyear',
  'runtime',
  'runtime_mins',
  'runtimemins',
  'duration',
  'mins',
  'votes',
  'num_votes',
  'numvotes',
  'imdb_votes',
  'imdbvotes',
  'tmdb_votes',
  'tmdbvotes',
  'seasons',
  'season',
  'episodes',
  'episode',
  'eps',
]);

export const TEXT_FIELDS = new Set([
  'title',
  'director',
  'directors',
  'keyword',
  'keywords',
  'text',
  'person',
  'people',
  'cast',
  'crew',
  'actor',
  'actors',
  'star',
  'stars',
  'writer',
  'writers',
  'composer',
  'composers',
  'music',
  'dop',
  'cinematographer',
  'cinematography',
  'creator',
  'creators',
  'showrunner',
  'studio',
  'studios',
  'network',
  'networks',
  'company',
  'tag',
  'tags',
  'topic',
  'theme',
  'provider',
  'providers',
  'streaming',
  'platform',
  'service',
  'country',
  'countries',
  'origin',
  'origin_country',
  'lang',
  'language',
  'original_language',
  'cert',
  'certification',
  'mpaa',
  'age',
  'status',
  'series_status',
  'awards',
  'award',
  'oscar',
  'oscars',
]);

export const MEDIA_TYPE_FIELD_NAMES = new Set(['type', 'mediatype', 'media_type']);

export const PREFIX_FIELD_REGEX = /^(genre|type|mediatype|media_type)\s*[:=]\s*/i;

export function normalizeFieldKey(raw: string): string {
  return raw.trim().toLowerCase().replace(/-/g, '_');
}
