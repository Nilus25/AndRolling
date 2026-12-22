import { getNumberFormatter } from '../../i18n/i18nHelpers';
import type { Locale } from '../../i18n/types';
import { formatCountryName, formatLanguageName } from '../formatters';
import { normalizeKey, unquote } from './lexer';
import {
  PREFIX_FIELD_REGEX,
  assertNever,
  normalizeFieldKey,
  type BooleanFlagChip,
  type BooleanFlagKind,
  type QueryChip,
} from './types';

export interface BooleanFlagDefinition {
  kind: BooleanFlagKind;
  positiveAliases: readonly string[];
  negatedAliases: readonly string[];
  preserveAliasOnBareMatch?: boolean;
  barePositiveRaw: string;
  bareNegativeRaw: string;
  chipClassName: string;
  formatLabel: (negated: boolean, locale: Locale) => string;
}

export const BOOLEAN_FLAG_DEFINITIONS: readonly BooleanFlagDefinition[] = [
  {
    kind: 'seen',
    positiveAliases: ['seen'],
    negatedAliases: ['unseen'],
    barePositiveRaw: 'seen',
    bareNegativeRaw: 'unseen',
    chipClassName: 'border-[#39FF14]/60 bg-[#39FF14]/15 text-[#39FF14]',
    formatLabel: (negated, locale) =>
      locale === 'ca'
        ? negated
          ? 'no vistes'
          : 'ja vistes'
        : negated
          ? 'unseen'
          : 'already watched',
  },
  {
    kind: 'started',
    positiveAliases: ['started'],
    negatedAliases: [],
    barePositiveRaw: 'started',
    bareNegativeRaw: 'started = false',
    chipClassName: 'border-[#9B6BFF]/70 bg-[#9B6BFF]/20 text-[#C8B2FF]',
    formatLabel: (negated, locale) =>
      locale === 'ca'
        ? negated
          ? 'no començades'
          : 'començades'
        : negated
          ? 'not started'
          : 'in progress',
  },
  {
    kind: 'rated',
    positiveAliases: ['rated'],
    negatedAliases: [],
    barePositiveRaw: 'rated',
    bareNegativeRaw: 'rated = false',
    chipClassName: 'border-[#D946EF]/70 bg-[#D946EF]/20 text-[#F5D0FE]',
    formatLabel: (negated, locale) =>
      locale === 'ca'
        ? negated
          ? 'sense valorar'
          : 'valorades'
        : negated
          ? 'not rated'
          : 'rated by you',
  },
  {
    kind: 'sequel',
    positiveAliases: ['sequel', 'sequels'],
    negatedAliases: ['no_sequels', 'nosequels', 'standalone'],
    preserveAliasOnBareMatch: true,
    barePositiveRaw: 'sequels',
    bareNegativeRaw: 'no_sequels',
    chipClassName: 'border-[#39FF14]/60 bg-[#39FF14]/15 text-[#39FF14]',
    formatLabel: (negated, locale) =>
      locale === 'ca'
        ? negated
          ? 'sense seqüeles'
          : 'només seqüeles'
        : negated
          ? 'excluding sequels'
          : 'sequels only',
  },
  {
    kind: 'subscriptions',
    positiveAliases: ['subscriptions', 'subscription', 'my_subscriptions'],
    negatedAliases: [],
    preserveAliasOnBareMatch: true,
    barePositiveRaw: 'subscriptions',
    bareNegativeRaw: 'subscriptions = false',
    chipClassName: 'border-[#00E5FF]/60 bg-[#00E5FF]/15 text-[#00E5FF]',
    formatLabel: (negated, locale) =>
      locale === 'ca'
        ? negated
          ? 'fora de les teves subscripcions'
          : 'a les teves subscripcions'
        : negated
          ? 'not on your subscriptions'
          : 'on your subscriptions',
  },
];

export const BOOLEAN_FLAG_BY_KIND: Record<BooleanFlagKind, BooleanFlagDefinition> =
  Object.fromEntries(
    BOOLEAN_FLAG_DEFINITIONS.map((def) => [def.kind, def]),
  ) as Record<BooleanFlagKind, BooleanFlagDefinition>;

export interface BooleanFlagAliasEntry {
  def: BooleanFlagDefinition;
  allowsComparator: boolean;
  negatedByDefault: boolean;
}

export const BOOLEAN_FLAG_LOOKUP: ReadonlyMap<string, BooleanFlagAliasEntry> = new Map(
  BOOLEAN_FLAG_DEFINITIONS.flatMap((def) => [
    ...def.positiveAliases.map(
      (alias): [string, BooleanFlagAliasEntry] => [
        alias,
        { def, allowsComparator: true, negatedByDefault: false },
      ],
    ),
    ...def.negatedAliases.map(
      (alias): [string, BooleanFlagAliasEntry] => [
        alias,
        { def, allowsComparator: false, negatedByDefault: true },
      ],
    ),
  ]),
);

const NEGATED_BARE_ALIASES = new Set(
  BOOLEAN_FLAG_DEFINITIONS.flatMap((def) => def.negatedAliases),
);

export function isNegatedBooleanFlag(raw: string): boolean {
  const compact = raw.toLowerCase().replace(/\s+/g, '');
  return (
    NEGATED_BARE_ALIASES.has(compact) ||
    compact.includes('=false') ||
    compact.includes('!=true')
  );
}

export function isBooleanFlagChip(chip: QueryChip): chip is BooleanFlagChip {
  return (
    chip.kind === 'seen' ||
    chip.kind === 'started' ||
    chip.kind === 'rated' ||
    chip.kind === 'sequel' ||
    chip.kind === 'subscriptions'
  );
}

const CA_SERIES_STATUS: Record<string, string> = {
  ended: 'finalitzada',
  returningseries: 'en emissió',
  canceled: 'cancel·lada',
  inproduction: 'en producció',
  planned: 'planificada',
  pilot: 'pilot',
};

function withCatalanDe(noun: string): string {
  const trimmed = noun.trim();
  if (/^[aeiouàèéíòóúüh]/i.test(trimmed)) {
    return `d’${trimmed}`;
  }
  return `de ${trimmed}`;
}

interface ScoreMeta {
  en: string;
  ca: string;
  suffix?: string;
}

const SCORE_LABEL_MAP: Record<string, ScoreMeta> = {
  rating: { en: 'rating', ca: 'nota' },
  imdb: { en: 'IMDb', ca: 'IMDb' },
  imdb_rating: { en: 'IMDb', ca: 'IMDb' },
  imdbrating: { en: 'IMDb', ca: 'IMDb' },
  tmdb: { en: 'TMDB', ca: 'TMDB' },
  tmdb_rating: { en: 'TMDB', ca: 'TMDB' },
  tmdbrating: { en: 'TMDB', ca: 'TMDB' },
  rt: { en: 'Rotten Tomatoes', ca: 'Rotten Tomatoes', suffix: '%' },
  rt_score: { en: 'Rotten Tomatoes', ca: 'Rotten Tomatoes', suffix: '%' },
  rotten: { en: 'Rotten Tomatoes', ca: 'Rotten Tomatoes', suffix: '%' },
  rotten_tomatoes: { en: 'Rotten Tomatoes', ca: 'Rotten Tomatoes', suffix: '%' },
  mc: { en: 'Metacritic', ca: 'Metacritic' },
  mc_score: { en: 'Metacritic', ca: 'Metacritic' },
  metacritic: { en: 'Metacritic', ca: 'Metacritic' },
  app: { en: 'And... Rolling!', ca: 'And... Rolling!' },
  app_rating: { en: 'And... Rolling!', ca: 'And... Rolling!' },
  apprating: { en: 'And... Rolling!', ca: 'And... Rolling!' },
  androlling: { en: 'And... Rolling!', ca: 'And... Rolling!' },
  popularity: { en: 'popularity', ca: 'popularitat' },
  pop: { en: 'popularity', ca: 'popularitat' },
};

const YEAR_FIELDS = new Set(['year', 'release_year', 'releaseyear']);
const RUNTIME_FIELDS = new Set(['runtime', 'runtime_mins', 'runtimemins', 'duration', 'mins']);
const VOTE_FIELDS = new Set([
  'votes',
  'num_votes',
  'numvotes',
  'imdb_votes',
  'imdbvotes',
  'tmdb_votes',
  'tmdbvotes',
]);
const COUNT_FIELDS = new Set(['seasons', 'season', 'episodes', 'episode', 'eps']);

export function parseComparisonRaw(
  raw: string,
): { field: string; comparator: string; value: string } | null {
  const match = raw.match(/^([a-zA-Z0-9_-]+)\s*(<=|>=|!=|<>|==|<|>|=)\s*(.+)$/);
  if (!match) return null;
  return { field: match[1], comparator: match[2], value: match[3] };
}

export function formatNumericComparisonValue(raw: string, locale: Locale): string {
  const parsed = parseComparisonRaw(raw);
  if (!parsed) return raw;
  const field = normalizeFieldKey(parsed.field);
  const op = parsed.comparator;
  const val = parsed.value;
  const num = Number(val);

  if (YEAR_FIELDS.has(field)) {
    if (locale === 'ca') {
      if (op === '>=') return `del ${val} o posterior`;
      if (op === '>') return `posterior al ${val}`;
      if (op === '<=') return `fins al ${val}`;
      if (op === '<') return `anterior al ${val}`;
      if (op === '!=' || op === '<>') return `no del ${val}`;
      return `del ${val}`;
    }
    if (op === '>=') return `from ${val} or later`;
    if (op === '>') return `after ${val}`;
    if (op === '<=') return `${val} or earlier`;
    if (op === '<') return `before ${val}`;
    if (op === '!=' || op === '<>') return `not from ${val}`;
    return `from ${val}`;
  }

  if (RUNTIME_FIELDS.has(field)) {
    if (locale === 'ca') {
      if (op === '<=') return `de màxim ${val} min`;
      if (op === '<') return `de menys de ${val} min`;
      if (op === '>=') return `d’almenys ${val} min`;
      if (op === '>') return `de més de ${val} min`;
      if (op === '!=' || op === '<>') return `no de ${val} min`;
      return `de ${val} min`;
    }
    if (op === '<=') return `up to ${val} min`;
    if (op === '<') return `under ${val} min`;
    if (op === '>=') return `at least ${val} min`;
    if (op === '>') return `over ${val} min`;
    if (op === '!=' || op === '<>') return `not ${val} min`;
    return `${val} min`;
  }

  if (VOTE_FIELDS.has(field)) {
    const formatter = getNumberFormatter(locale);
    const formattedVotes = Number.isFinite(num) ? formatter.format(num) : val;
    const isImdb = field.startsWith('imdb');
    const isTmdb = field.startsWith('tmdb');
    const unit =
      locale === 'ca'
        ? isImdb
          ? 'vots d’IMDb'
          : isTmdb
            ? 'vots de TMDB'
            : 'vots'
        : isImdb
          ? 'IMDb votes'
          : isTmdb
            ? 'TMDB votes'
            : 'votes';
    if (op === '>=') return `${formattedVotes}+ ${unit}`;
    if (op === '>') return locale === 'ca' ? `més de ${formattedVotes} ${unit}` : `over ${formattedVotes} ${unit}`;
    if (op === '<=') return locale === 'ca' ? `fins a ${formattedVotes} ${unit}` : `up to ${formattedVotes} ${unit}`;
    if (op === '<') return locale === 'ca' ? `menys de ${formattedVotes} ${unit}` : `under ${formattedVotes} ${unit}`;
    if (op === '!=' || op === '<>') return locale === 'ca' ? `sense ${formattedVotes} ${unit}` : `not ${formattedVotes} ${unit}`;
    return `${formattedVotes} ${unit}`;
  }

  if (COUNT_FIELDS.has(field)) {
    const isSeason = field.startsWith('season');
    const singular = num === 1;
    const unit =
      locale === 'ca'
        ? isSeason
          ? singular
            ? 'temporada'
            : 'temporades'
          : singular
            ? 'episodi'
            : 'episodis'
        : isSeason
          ? singular
            ? 'season'
            : 'seasons'
          : singular
            ? 'episode'
            : 'episodes';
    if (locale === 'ca') {
      if (op === '<=') return `fins a ${val} ${unit}`;
      if (op === '<') return `menys de ${val} ${unit}`;
      if (op === '>=') return `almenys ${val} ${unit}`;
      if (op === '>') return `més de ${val} ${unit}`;
      if (op === '!=' || op === '<>') return `no ${val} ${unit}`;
      return `${val} ${unit}`;
    }
    if (op === '<=') return `up to ${val} ${unit}`;
    if (op === '<') return `under ${val} ${unit}`;
    if (op === '>=') return `at least ${val} ${unit}`;
    if (op === '>') return `over ${val} ${unit}`;
    if (op === '!=' || op === '<>') return `not ${val} ${unit}`;
    return `${val} ${unit}`;
  }

  const meta = SCORE_LABEL_MAP[field];
  const label = meta ? meta[locale] : field;
  const suffix = meta?.suffix ?? '';

  if (op === '>=') return `${label} ${val}${suffix}+`;
  if (op === '>') return locale === 'ca' ? `${label} > ${val}${suffix}` : `${label} over ${val}${suffix}`;
  if (op === '<=') return locale === 'ca' ? `${label} màx. ${val}${suffix}` : `${label} up to ${val}${suffix}`;
  if (op === '<') return locale === 'ca' ? `${label} < ${val}${suffix}` : `${label} under ${val}${suffix}`;
  if (op === '!=' || op === '<>') {
    return locale === 'ca' ? `${label} diferent de ${val}${suffix}` : `${label} not ${val}${suffix}`;
  }
  return `${label} ${val}${suffix}`;
}

type TextFieldFormatter = (val: string, locale: Locale) => string;

interface TextFieldRegistrySpec {
  aliases: readonly string[];
  format: TextFieldFormatter;
}

const TEXT_FIELD_SPECS: readonly TextFieldRegistrySpec[] = [
  {
    aliases: ['director', 'directors'],
    format: (val, locale) => (locale === 'ca' ? `dirigides per ${val}` : `directed by ${val}`),
  },
  {
    aliases: ['actor', 'actors', 'star', 'stars'],
    format: (val, locale) => (locale === 'ca' ? `amb ${val} al repartiment` : `starring ${val}`),
  },
  {
    aliases: ['writer', 'writers'],
    format: (val, locale) => (locale === 'ca' ? `amb guió ${withCatalanDe(val)}` : `written by ${val}`),
  },
  {
    aliases: ['composer', 'composers', 'music'],
    format: (val, locale) => (locale === 'ca' ? `amb música ${withCatalanDe(val)}` : `music by ${val}`),
  },
  {
    aliases: ['dop', 'cinematographer', 'cinematography'],
    format: (val, locale) =>
      locale === 'ca' ? `amb fotografia ${withCatalanDe(val)}` : `cinematography by ${val}`,
  },
  {
    aliases: ['creator', 'creators', 'showrunner'],
    format: (val, locale) => (locale === 'ca' ? `creades per ${val}` : `created by ${val}`),
  },
  {
    aliases: ['person', 'people', 'cast', 'crew'],
    format: (val, locale) => (locale === 'ca' ? `amb ${val}` : `featuring ${val}`),
  },
  {
    aliases: ['studio', 'studios', 'network', 'networks', 'company'],
    format: (val, locale) => (locale === 'ca' ? withCatalanDe(val) : `from ${val}`),
  },
  {
    aliases: ['provider', 'providers', 'streaming', 'platform', 'service'],
    format: (val, locale) => (locale === 'ca' ? `a ${val}` : `on ${val}`),
  },
  {
    aliases: ['country', 'countries', 'origin', 'origin_country'],
    format: (val, locale) => {
      const name = formatCountryName(val, locale);
      return locale === 'ca' ? withCatalanDe(name ?? val.toUpperCase()) : `from ${name ?? val.toUpperCase()}`;
    },
  },
  {
    aliases: ['lang', 'language', 'original_language'],
    format: (val, locale) => {
      const name = formatLanguageName(val, locale);
      return locale === 'ca' ? `en ${(name ?? val).toLowerCase()}` : `in ${name ?? val}`;
    },
  },
  {
    aliases: ['cert', 'certification', 'mpaa', 'age'],
    format: (val, locale) => (locale === 'ca' ? `classificació ${val}` : `rated ${val}`),
  },
  {
    aliases: ['status', 'series_status'],
    format: (val, locale) =>
      locale === 'ca'
        ? `estat: ${CA_SERIES_STATUS[normalizeKey(val)] ?? val.toLowerCase()}`
        : `status: ${val}`,
  },
  {
    aliases: ['tag', 'tags', 'topic', 'theme'],
    format: (val, locale) => (locale === 'ca' ? `amb l’etiqueta "${val}"` : `tagged "${val}"`),
  },
  {
    aliases: ['awards', 'award', 'oscar', 'oscars'],
    format: (val, locale) => (locale === 'ca' ? `amb premis ${val}` : `with ${val} awards`),
  },
  {
    aliases: ['title'],
    format: (val, locale) => (locale === 'ca' ? `amb títol "${val}"` : `titled "${val}"`),
  },
  {
    aliases: ['list', 'watchlist', 'in_list'],
    format: (val, locale) => (locale === 'ca' ? `a la llista "${val}"` : `in list "${val}"`),
  },
];

const TEXT_FIELD_FORMATTERS: ReadonlyMap<string, TextFieldFormatter> = new Map(
  TEXT_FIELD_SPECS.flatMap((spec) => spec.aliases.map((alias): [string, TextFieldFormatter] => [alias, spec.format])),
);

export function formatTextFieldRaw(raw: string, locale: Locale): string {
  const colonIdx = raw.indexOf(':');
  if (colonIdx <= 0) {
    const val = unquote(raw);
    return locale === 'ca' ? `amb "${val}"` : `matching "${val}"`;
  }
  const field = normalizeFieldKey(raw.slice(0, colonIdx));
  const val = unquote(raw.slice(colonIdx + 1));
  const formatter = TEXT_FIELD_FORMATTERS.get(field);
  if (formatter) {
    return formatter(val, locale);
  }
  return locale === 'ca' ? `amb "${val}"` : `matching "${val}"`;
}

export function stripTermPrefix(raw: string): string {
  return unquote(raw.replace(PREFIX_FIELD_REGEX, ''));
}

export function getQueryChipBadgeClass(chip: QueryChip): string {
  switch (chip.kind) {
    case 'operator':
    case 'paren':
      return 'border-[#00E5FF]/60 bg-[#00E5FF]/15 text-[#00E5FF]';
    case 'not':
      return 'border-[#FF2E54]/70 bg-[#FF2E54]/20 text-[#FF6B8A]';
    case 'seen':
    case 'started':
    case 'rated':
    case 'sequel':
    case 'subscriptions':
      return BOOLEAN_FLAG_BY_KIND[chip.kind].chipClassName;
    case 'comparison': {
      const lower = chip.raw.toLowerCase();
      if (lower.startsWith('rating') || lower.startsWith('imdb')) {
        return 'border-[#FFE600]/65 bg-[#FFE600]/15 text-[#FFE600]';
      }
      if (lower.startsWith('runtime') || lower.startsWith('duration') || lower.startsWith('mins')) {
        return 'border-[#00E5FF]/65 bg-[#00E5FF]/15 text-[#00E5FF]';
      }
      return 'border-cyan-300/40 bg-[#0D213F] text-cyan-100';
    }
    case 'genre':
    case 'mediaType':
    case 'text':
      return 'border-cyan-300/40 bg-[#0D213F] text-cyan-50';
    case 'unknown':
      return 'border-[#FF2E54]/60 bg-[#FF2E54]/15 text-rose-200';
    default:
      return assertNever(chip);
  }
}
