import type { QueryFlavor } from '../../types/api';
import type { FlavorDescriptor, QueryChip } from './types';

export const QUERY_FLAVORS: FlavorDescriptor[] = [
  {
    id: 'NETFLIX_AND_CHILL',
    name: 'Netflix & Chill',
    tagline: 'Clean & classic boolean keywords',
    andLabel: 'AND',
    orLabel: 'OR',
    notLabel: 'NOT',
  },
  {
    id: 'MOVIE_GEEK',
    name: 'Movie Geek',
    tagline: 'Computer science operators',
    andLabel: '&&',
    orLabel: '||',
    notLabel: '!',
  },
  {
    id: 'CINEPHILE',
    name: 'Cinephile',
    tagline: 'Formal philosophy & propositional logic',
    andLabel: '\u2227',
    orLabel: '\u2228',
    notLabel: '\u00AC',
  },
  {
    id: 'VO_ENTHUSIAST',
    name: 'V.O. Enthusiast',
    tagline: 'Natural prose connectors',
    andLabel: 'and',
    orLabel: 'or',
    notLabel: 'without',
  },
];

export function getFlavorDescriptor(flavor: QueryFlavor | undefined): FlavorDescriptor {
  return QUERY_FLAVORS.find((f) => f.id === flavor) ?? QUERY_FLAVORS[0];
}

export function formatOperatorLabel(op: 'AND' | 'OR' | 'NOT', flavor: QueryFlavor | undefined): string {
  const desc = getFlavorDescriptor(flavor);
  if (op === 'AND') return desc.andLabel;
  if (op === 'OR') return desc.orLabel;
  return desc.notLabel;
}

export function formatChipLabel(chip: QueryChip, flavor: QueryFlavor | undefined): string {
  if (chip.kind === 'operator' && (chip.raw === 'AND' || chip.raw === 'OR')) {
    return formatOperatorLabel(chip.raw, flavor);
  }
  if (chip.kind === 'not') {
    return formatOperatorLabel('NOT', flavor);
  }
  return chip.raw;
}
