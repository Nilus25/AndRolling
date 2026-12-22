import type { FilterState } from '../types/api';
import { EMPTY_STRING_ARRAY } from './constants';

export function countActiveFilters(filter: FilterState, isGuest = false): number {
  const originCountries = filter.originCountries ?? EMPTY_STRING_ARRAY;
  const certifications = filter.certifications ?? EMPTY_STRING_ARRAY;
  const originalLanguages = filter.originalLanguages ?? EMPTY_STRING_ARRAY;
  const seriesStatuses = filter.seriesStatuses ?? EMPTY_STRING_ARRAY;
  const includeLists = filter.includeLists ?? EMPTY_STRING_ARRAY;
  const excludeLists = filter.excludeLists ?? EMPTY_STRING_ARRAY;
  const onlyOnMySubscriptions = filter.onlyOnMySubscriptions ?? false;

  return (
    (filter.minRating ? 1 : 0) +
    (filter.maxRating ? 1 : 0) +
    (filter.minYear ? 1 : 0) +
    (filter.maxYear ? 1 : 0) +
    (filter.minRuntime ? 1 : 0) +
    (filter.maxRuntime ? 1 : 0) +
    (filter.minVotes ? 1 : 0) +
    (filter.maxVotes ? 1 : 0) +
    (filter.minSeasons ? 1 : 0) +
    (filter.maxSeasons ? 1 : 0) +
    (filter.keywords?.trim() ? 1 : 0) +
    (filter.query?.trim() ? 1 : 0) +
    (!isGuest && filter.startedOnly ? 1 : 0) +
    (onlyOnMySubscriptions ? 1 : 0) +
    filter.genres.length +
    filter.mediaTypes.length +
    originCountries.length +
    certifications.length +
    originalLanguages.length +
    seriesStatuses.length +
    includeLists.length +
    excludeLists.length
  );
}
