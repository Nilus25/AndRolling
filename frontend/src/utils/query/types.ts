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
  | 'unknown';

export interface QueryChip {
  id: string;
  kind: ChipKind;
  raw: string;
}

export interface QueryValidationResult {
  valid: boolean;
  error: string | null;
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
}

export interface FlavorDescriptor {
  id: QueryFlavor;
  name: string;
  tagline: string;
  andLabel: string;
  orLabel: string;
  notLabel: string;
}

export const MAX_QUERY_LENGTH = 1000;
export const MAX_QUERY_TOKENS = 100;
export const MAX_QUERY_DEPTH = 10;

export const NUMERIC_FIELDS = new Set([
  'rating',
  'imdb_rating',
  'imdbrating',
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
]);

export const TEXT_FIELDS = new Set(['title', 'director', 'directors', 'keyword', 'keywords', 'text']);

export const MEDIA_TYPE_FIELD_NAMES = new Set(['type', 'mediatype', 'media_type']);

export const PREFIX_FIELD_REGEX = /^(genre|type|mediatype|media_type)\s*[:=]\s*/i;
