export type QueryFlavor = 'NETFLIX_AND_CHILL' | 'MOVIE_GEEK' | 'CINEPHILE' | 'VO_ENTHUSIAST';
export type UserRole = 'USER' | 'ADMIN';

export interface UserSubscription {
  providerId: number;
  regionCode: string;
  providerName?: string;
}

export interface TitleRefDto {
  imdbId: string | null;
  tmdbId: number | null;
  mediaType: string | null;
  title: string | null;
  year: number | null;
}

export interface AccountImportReportResponse {
  dryRun: boolean;
  overwriteConflicts: boolean;
  preferencesWillUpdate: boolean;
  streamingSubscriptionsToAdd: number;
  watchlistsToCreate: number;
  watchlistsToMerge: number;
  watchlistsToOverwrite: number;
  watchStatusToAdd: number;
  watchStatusToUpdate: number;
  ratingsToAdd: number;
  ratingsToUpdate: number;
  reviewsToAdd: number;
  reviewsSkippedAsDuplicate: number;
  subscriptionsToAdd: number;
  pinsToAdd: number;
  pinsSkippedDueToLimit: number;
  tagVotesToApply: number;
  friendsAccepted?: number;
  friendRequestsSent?: number;
  friendsSkipped?: number;
  directSharesAdded?: number;
  directSharesSkipped?: number;
  roomCommentsAdded?: number;
  roomSuggestionsAdded?: number;
  roomVotesAdded?: number;
  roomItemsSkipped?: number;
  likedWatchlistsAdded?: number;
  unresolvedTitles: TitleRefDto[];
}

export interface UserResponse {
  id: string;
  name: string;
  role?: UserRole;
  lastGeneratedMediaId: string | null;
  lastGeneratedAt: string | null;
  seenCount: number;
  inProgressCount?: number;
  queryFlavor: QueryFlavor;
  watchRegion?: string | null;
  subscriptions?: UserSubscription[];
}

export interface MediaItemResponse {
  id: string;
  imdbId: string | null;
  tmdbId?: number | null;
  title: string;
  originalTitle: string | null;
  director: string;
  releaseYear: number | null;
  rating: number | null;
  runtimeMinutes: number | null;
  numVotes: number | null;
  imdbRating?: number | null;
  imdbVotes?: number | null;
  tmdbRating?: number | null;
  tmdbVotes?: number | null;
  rtCriticScore?: number | null;
  metacriticScore?: number | null;
  appRating?: number | null;
  appRatingCount?: number;
  userRating?: number | null;
  lastWatchedAt?: string | null;
  posterPath?: string | null;
  backdropPath?: string | null;
  originalLanguage?: string | null;
  originCountry?: string | null;
  rated?: string | null;
  overview?: string | null;
  mediaType: string;
  imdbUrl: string | null;
  genres: string[];
}

export interface UserDetailsResponse {
  id: string;
  name: string;
  role?: UserRole;
  queryFlavor: QueryFlavor;
  watchRegion?: string | null;
  subscriptions?: UserSubscription[];
  unseenLastGeneratedPrompt: MediaItemResponse | null;
  seenItems: MediaItemResponse[];
  inProgressItems?: MediaItemResponse[];
}

export interface AdminOverviewResponse {
  totalUsers: number;
  totalAdmins: number;
  totalWatchlists: number;
  officialWatchlists: number;
  totalMediaItems: number;
}

export type TelemetryRange = '24h' | '7d' | '30d' | '1y' | '5y';

export interface TelemetryEventBreakdown {
  eventName: string;
  dimensionKey: string;
  count: number;
}

export interface TelemetryTimeSeriesPoint {
  bucketStart: string;
  guideCtaClicks: number;
  guestActivations: number;
  signups: number;
  spinsCompleted: number;
  titleActions: number;
}

export interface VitalTrendPoint {
  bucketStart: string;
  p75Value: number;
  sampleCount: number;
}

export interface TelemetryVitalSummary {
  route: string;
  metricName: 'LCP' | 'INP' | 'CLS' | 'FCP' | 'TTFB';
  deviceClass: 'mobile' | 'desktop';
  sampleCount: number;
  p75Value: number;
  rating: 'good' | 'needs_improvement' | 'poor';
  trend: VitalTrendPoint[];
}

export interface TelemetrySummaryResponse {
  range: TelemetryRange;
  bucketResolution: string;
  eventTotals: Record<string, number>;
  eventBreakdowns: TelemetryEventBreakdown[];
  timeSeries: TelemetryTimeSeriesPoint[];
  vitals: TelemetryVitalSummary[];
}

export interface AdminUserResponse {
  id: string;
  name: string;
  role: UserRole;
  createdAt: string;
  seenCount: number;
  ownedWatchlistCount: number;
}

export type WatchlistVisibility = 'PRIVATE' | 'FRIENDS' | 'PUBLIC';
export type WatchlistShareRole = 'VIEWER' | 'EDITOR';
export type LiveWatchlistOperator = 'UNION' | 'INTERSECTION' | 'DIFFERENCE';

export interface LiveWatchlistSourceResponse {
  kind: 'PERSISTED' | 'VIRTUAL' | 'UNAVAILABLE';
  id: string | null;
  label: string | null;
  ownerName: string | null;
  available: boolean;
}

export interface CreateLiveWatchlistRequest {
  name: string;
  operator: LiveWatchlistOperator;
  sources: string[];
  visibility?: WatchlistVisibility;
}

export interface UpdateLiveWatchlistRequest {
  operator: LiveWatchlistOperator;
  sources: string[];
}

export interface SkippedImportItemResponse {
  imdbId: string;
  title: string;
  rawType: string;
  reason: string;
}

export interface WatchlistImportReportResponse {
  linkedCount: number;
  newlyCatalogedCount: number;
  skippedItems: SkippedImportItemResponse[];
  seenApplied?: number;
  ratingsApplied?: number;
  reviewsAdded?: number;
}

export interface WatchlistImportPreviewResponse {
  totalRows: number;
  matchedInCatalog: number;
  needsExternalLookup: number;
  hasPersonalData: boolean;
  watchStatusToAdd: number;
  ratingsToAdd: number;
  ratingsToUpdate: number;
  reviewsToAdd: number;
  skippedItems: SkippedImportItemResponse[];
  suggestedName?: string | null;
}

export interface LetterboxdImportOptionsPayload {
  importWatched: boolean;
  importRatings: boolean;
  importDiaryAndReviews: boolean;
  importWatchlist: boolean;
  watchlistName: string;
  selectedListSlugs: string[] | null;
  importListTags: boolean;
  includeOrphaned: boolean;
  overwriteConflicts: boolean;
}

export interface LetterboxdDetectedListResponse {
  slug: string;
  name: string;
  itemCount: number;
  tags: string[];
}

export interface LetterboxdImportPreviewResponse {
  watchedCount: number;
  ratingsCount: number;
  diaryCount: number;
  reviewsCount: number;
  watchlistCount: number;
  orphanedCount: number;
  detectedLists: LetterboxdDetectedListResponse[];
  uniqueTitles: number;
  matchedInCatalog: number;
  needsExternalLookup: number;
  externalLookupCap: number;
  warnings: string[];
}

export interface LetterboxdUnresolvedTitleResponse {
  title: string;
  year: number | null;
  reason: string;
}

export interface LetterboxdImportReportResponse {
  matchedInCatalog: number;
  newlyCataloged: number;
  resolvedViaBoxdIt: number;
  seenAdded: number;
  ratingsAdded: number;
  ratingsUpdated: number;
  reviewsAdded: number;
  reviewsSkippedAsDuplicate: number;
  reviewsTruncated: number;
  watchlistsCreated: number;
  watchlistsUpdated: number;
  watchlistItemsLinked: number;
  unresolvedTitles: LetterboxdUnresolvedTitleResponse[];
  warnings: string[];
}

export type LetterboxdImportPhase =
  | 'QUEUED'
  | 'RESOLVING_TITLES'
  | 'APPLYING_ACTIVITY'
  | 'CREATING_WATCHLISTS'
  | 'COMPLETED'
  | 'FAILED';

export interface LetterboxdImportJobStatusResponse {
  jobId: string;
  phase: LetterboxdImportPhase;
  processedTitles: number;
  totalTitlesToResolve: number;
  currentStepLabel: string;
  startedAt: string;
  updatedAt: string;
  report: LetterboxdImportReportResponse | null;
  error: string | null;
}

export interface ImdbRatingsImportReportResponse {
  dryRun: boolean;
  overwriteConflicts: boolean;
  totalRows: number;
  matchedInCatalog: number;
  newlyCatalogedCount: number;
  needsExternalLookup: number;
  watchStatusToAdd: number;
  ratingsToAdd: number;
  ratingsToUpdate: number;
  reviewsToAdd: number;
  reviewsSkippedAsDuplicate: number;
  skippedItems: SkippedImportItemResponse[];
}

export interface CatalogSyncReportResponse {
  backfilledCount: number;
  discoveredCount: number;
  omdbEnrichedCount: number;
}

export interface WatchlistTagResponse {
  slug: string;
  label: string;
  curated?: boolean;
}

export interface WatchlistTagLinkResponse {
  parentSlug: string;
  childSlug: string;
}

export type WatchStatus = 'SEEN' | 'IN_PROGRESS';

export interface WatchlistResponse {
  id: string;
  name: string;
  itemCount: number;
  updatedAt: string;
  owned: boolean;
  ownerName: string;
  visibility: WatchlistVisibility;
  shareCode: string | null;
  official: boolean;
  pinned?: boolean;
  tags?: WatchlistTagResponse[];
  tagLinks?: WatchlistTagLinkResponse[];
  importReport?: WatchlistImportReportResponse | null;
  directlyShared?: boolean;
  directShareCount?: number;
  roomsEnabled?: boolean;
  pendingSuggestionCount?: number;
  canEdit?: boolean;
  directShareRole?: WatchlistShareRole | null;
  liveLinked?: boolean;
  liveOperator?: LiveWatchlistOperator | null;
  liveSources?: LiveWatchlistSourceResponse[];
  unavailableSourceCount?: number;
  likeCount?: number;
  likedByMe?: boolean;
}

export type VirtualWatchlistKind = 'SEEN' | 'IN_PROGRESS' | 'REVIEWED';

export interface VirtualWatchlistResponse {
  id: string;
  kind: VirtualWatchlistKind;
  itemCount: number;
}

export interface WatchlistLibraryResponse {
  mine: WatchlistResponse[];
  sharedWithMe?: WatchlistResponse[];
  subscribed: WatchlistResponse[];
  official: WatchlistResponse[];
  virtualLists: VirtualWatchlistResponse[];
}

export interface FriendSummaryResponse {
  userId: string;
  username: string;
  since: string;
}

export interface PendingFriendRequestResponse {
  userId: string;
  username: string;
  createdAt: string;
}

export interface SendFriendRequestResponse {
  status: 'PENDING' | 'ACCEPTED';
  userId: string;
  username: string;
  createdAt: string;
  respondedAt: string | null;
}

export interface SocialOverviewResponse {
  friendCode: string;
  friends: FriendSummaryResponse[];
  incomingRequests: PendingFriendRequestResponse[];
  outgoingRequests: PendingFriendRequestResponse[];
}

export type SuggestionStatus = 'PENDING' | 'ACCEPTED' | 'DISMISSED';
export type SuggestionResolutionAction = 'ACCEPT' | 'DISMISS' | 'REOPEN';

export interface WatchlistSuggestionResponse {
  id: string;
  watchlistId: string;
  media: MediaItemResponse;
  authorUserId: string;
  authorName: string;
  note: string | null;
  status: SuggestionStatus;
  voteCount: number;
  viewerVoted: boolean;
  alreadyInWatchlist: boolean;
  canWithdraw: boolean;
  canModerate: boolean;
  resolvedByName: string | null;
  resolvedAt: string | null;
  createdAt: string;
}

export interface WatchlistCommentResponse {
  id: string;
  watchlistId: string;
  authorUserId: string;
  authorName: string;
  authorIsOwner: boolean;
  authorIsAdmin: boolean;
  body: string;
  edited: boolean;
  canEdit: boolean;
  canDelete: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface WatchlistRoomResponse {
  watchlistId: string;
  watchlistName: string;
  ownerName: string;
  visibility: WatchlistVisibility;
  official: boolean;
  owned: boolean;
  roomsEnabled: boolean;
  canModerate: boolean;
  canToggleRoom: boolean;
  canContribute: boolean;
  pendingSuggestionCount: number;
  totalSuggestions: number;
  totalComments: number;
  suggestions: WatchlistSuggestionResponse[];
  comments: WatchlistCommentResponse[];
}

export interface VoteToggleResponse {
  voted: boolean;
  voteCount: number;
}

export interface ResolveSuggestionResponse {
  suggestionId: string;
  status: SuggestionStatus;
  addedToWatchlist: boolean;
  removedFromWatchlist: boolean;
  resolvedAt: string | null;
}

export interface AdminModerationSuggestionResponse {
  id: string;
  watchlistId: string;
  watchlistName: string;
  watchlistVisibility: WatchlistVisibility;
  officialWatchlist: boolean;
  watchlistOwnerName: string;
  mediaId: string;
  mediaTitle: string;
  mediaReleaseYear: number | null;
  mediaType: string;
  authorUserId: string;
  authorName: string;
  note: string | null;
  status: SuggestionStatus;
  voteCount: number;
  createdAt: string;
}

export interface AdminModerationCommentResponse {
  id: string;
  watchlistId: string;
  watchlistName: string;
  watchlistVisibility: WatchlistVisibility;
  officialWatchlist: boolean;
  watchlistOwnerName: string;
  authorUserId: string;
  authorName: string;
  body: string;
  edited: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface AdminRoomModerationResponse {
  suggestions: AdminModerationSuggestionResponse[];
  comments: AdminModerationCommentResponse[];
}

export interface DirectShareRecipientResponse {
  userId: string;
  username: string;
  role?: WatchlistShareRole;
  sharedAt: string;
}

export interface WatchlistCreatorReviewResponse {
  creatorName: string;
  rating: number | null;
  reviewText: string | null;
  watchedAt: string | null;
  updatedAt: string | null;
}

export type PublicWatchlistSort = 'MOST_LIKED' | 'MOST_FOLLOWED' | 'NEWEST';

export interface PublicTagTreeNodeResponse {
  slug: string;
  label: string;
  curated: boolean;
  watchlistCount: number;
  children: PublicTagTreeNodeResponse[];
}

export interface ToggleWatchlistLikeResponse {
  watchlistId: string;
  liked: boolean;
  likeCount: number;
}

export interface PublicWatchlistHitResponse {
  id: string;
  name: string;
  itemCount: number;
  updatedAt: string;
  ownerName: string;
  official: boolean;
  subscriberCount: number;
  tags: WatchlistTagResponse[];
  likeCount?: number;
  likedByMe?: boolean;
  liveLinked?: boolean;
  liveOperator?: LiveWatchlistOperator | null;
}

export interface PublicWatchlistSearchResponse {
  official: PublicWatchlistHitResponse[];
  community: PublicWatchlistHitResponse[];
  hasMore: boolean;
  nextCursor?: string | null;
}

export interface MatchedStreamingOfferResponse {
  providerId: number;
  providerName: string;
  logoPath: string | null;
  monetizationType: 'FLATRATE' | 'FREE' | 'ADS' | 'RENT' | 'BUY';
  regionCode?: string;
}

export interface WatchProviderOption {
  providerId: number;
  name: string;
  logoPath: string | null;
  displayPriority: number;
  availableRegions: string[];
  featured: boolean;
}

export interface WatchlistItemResponse {
  item: MediaItemResponse;
  seen: boolean;
  inProgress?: boolean;
  matchedOffers?: MatchedStreamingOfferResponse[];
  inOwnedWatchlistIds?: string[];
}

export interface PagedWatchlistItemsResponse {
  items: WatchlistItemResponse[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  hasMore: boolean;
  unseenCount: number;
  avgRating: number | null;
  topGenre: string | null;
  unavailableSourceCount?: number;
}

export interface SelectionResponse {
  picked: MediaItemResponse;
  reelCandidates: MediaItemResponse[];
  matchedOffers?: MatchedStreamingOfferResponse[];
}

export interface WatchlistUpdatePreviewResponse {
  added: MediaItemResponse[];
  removed: MediaItemResponse[];
}

export interface WatchlistUpdateApplyOptions {
  excludeAddedIds: string[];
  keepRemovedIds: string[];
  markSeenIds: string[];
}

export interface FilterMetadata {
  genres: string[];
  mediaTypes: string[];
  minYear: number;
  originCountries?: string[];
  originalLanguages?: string[];
  certifications?: string[];
  seriesStatuses?: string[];
  popularTags?: string[];
}

export type SortBy =
  | 'DEFAULT'
  | 'RATING'
  | 'YEAR'
  | 'RUNTIME'
  | 'VOTES'
  | 'TITLE'
  | 'UNSEEN'
  | 'STARTED'
  | 'MY_RATING'
  | 'WATCHED_AT'
  | 'APP_RATING'
  | 'ADDED_AT';
export type SortDirection = 'ASC' | 'DESC';

export interface ReviewResponse {
  id: string;
  mediaId: string;
  rating: number | null;
  reviewText: string | null;
  watchedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface MediaReviewsResponse {
  mediaId: string;
  appRating: number | null;
  appRatingCount: number;
  userRating: number | null;
  reviews: ReviewResponse[];
}

export interface UpsertReviewRequest {
  rating: number | null;
  reviewText: string | null;
  watchedAt: string | null;
}

export interface SeriesRunResponse {
  seasons: number | null;
  episodes: number | null;
  status: string | null;
}

export interface FranchiseResponse {
  tmdbCollectionId: number;
  name: string;
  posterPath: string | null;
  partNumber: number | null;
  totalParts: number | null;
}

export interface CastMemberResponse {
  tmdbPersonId: number;
  name: string;
  profilePath: string | null;
  billingOrder: number | null;
}

export interface CrewMemberResponse {
  tmdbPersonId: number;
  name: string;
  profilePath: string | null;
  job: string;
}

export interface StudioResponse {
  tmdbCompanyId: number;
  kind: 'PRODUCTION' | 'NETWORK' | string;
  name: string;
  logoPath: string | null;
}

export interface StreamingOfferResponse {
  tmdbProviderId: number;
  name: string;
  logoPath: string | null;
  offerType: 'SUBSCRIPTION' | 'FREE' | 'WITH_ADS' | 'RENT' | 'BUY' | string;
}

export interface RegionalAvailabilityResponse {
  region: string;
  justWatchLink: string | null;
  offers: StreamingOfferResponse[];
}

export interface UserMediaRelationResponse {
  seen: boolean;
  inProgress: boolean;
  userRating: number | null;
  lastWatchedAt: string | null;
  containingWatchlistIds?: string[];
}

export interface CatalogSearchItemResponse {
  mediaId: string | null;
  tmdbId: number | null;
  mediaType: string;
  title: string;
  originalTitle: string | null;
  director?: string | null;
  releaseYear: number | null;
  runtimeMinutes?: number | null;
  posterPath: string | null;
  rating: number | null;
  tmdbRating: number | null;
  imdbRating: number | null;
  appRating: number | null;
  appRatingCount: number | null;
  userRating?: number | null;
  popularity: number | null;
  overview: string | null;
  genres: string[];
  inLocalCatalog: boolean;
  inOwnedWatchlistIds: string[];
}

export type CatalogTypeFilter = 'all' | 'movie' | 'tv';

export interface CatalogSearchResponse {
  query: string;
  tmdbIncluded: boolean;
  hasMore?: boolean;
  nextOffset?: number | null;
  items: CatalogSearchItemResponse[];
}

export interface CatalogBrowseResponse {
  type: CatalogTypeFilter;
  offset: number;
  limit: number;
  hasMore: boolean;
  nextOffset: number | null;
  items: CatalogSearchItemResponse[];
}

export interface TitleTagResponse {
  slug: string;
  label: string;
  source: string;
  voteScore: number;
  userVote?: number;
  hidden?: boolean;
}

export interface CommunityTagOptionResponse {
  slug: string;
  label: string;
  source: string;
  curated: boolean;
  usageCount: number;
}

export interface AttachTitleTagResponse {
  tag: TitleTagResponse;
  tags: TitleTagResponse[];
}

export interface VoteTitleTagResponse {
  slug: string;
  voteScore: number;
  userVote: number;
  removed: boolean;
  hidden: boolean;
  tags: TitleTagResponse[];
}

export type AdminTagSourceFilter = 'ALL' | 'USER' | 'SYSTEM';
export type AdminTagStatusFilter = 'ALL' | 'ACTIVE' | 'BLOCKED' | 'NEGATIVE';

export interface AdminCommunityTagResponse {
  slug: string;
  label: string;
  source: string;
  curated: boolean;
  blocked: boolean;
  createdByUsername: string | null;
  titleCount: number;
  totalVoteScore: number;
  negativeTitleCount: number;
  watchlistCount: number;
}

export interface AdminTitleTagAssignmentResponse {
  mediaId: string;
  mediaTitle: string;
  mediaReleaseYear: number | null;
  tagSlug: string;
  tagLabel: string;
  tagSource: string;
  addedBy: string;
  voteScore: number;
}

export interface AdminCommunityTagsResponse {
  tags: AdminCommunityTagResponse[];
  totalTags: number;
  assignments: AdminTitleTagAssignmentResponse[];
  totalAssignments: number;
}

export interface AdminMergeTagsResponse {
  sourceSlug: string;
  targetSlug: string;
  movedTitleLinks: number;
  movedVotes: number;
  movedWatchlistLinks: number;
}

export interface MediaDetailsResponse {
  item: MediaItemResponse;
  tagline: string | null;
  trailerYoutubeKey: string | null;
  popularity: number | null;
  awardsText: string | null;
  seriesRun: SeriesRunResponse | null;
  franchise: FranchiseResponse | null;
  cast: CastMemberResponse[];
  crew: CrewMemberResponse[];
  studios: StudioResponse[];
  availability: RegionalAvailabilityResponse | null;
  userState: UserMediaRelationResponse | null;
  tags?: TitleTagResponse[];
}

export interface FilterState {
  minRating: string;
  maxRating: string;
  minYear: string;
  maxYear: string;
  minRuntime: string;
  maxRuntime: string;
  minVotes: string;
  maxVotes: string;
  genres: string[];
  mediaTypes: string[];
  keywords: string;
  excludeSeen: boolean;
  startedOnly: boolean;
  query: string;
  originCountries?: string[];
  certifications?: string[];
  originalLanguages?: string[];
  minSeasons?: string;
  maxSeasons?: string;
  seriesStatuses?: string[];
  excludeSequels?: boolean;
  onlyOnMySubscriptions?: boolean;
  watchRegion?: string;
  subscriptions?: UserSubscription[];
  includeLists?: string[];
  excludeLists?: string[];
}

export type WatchlistOperationMode =
  | 'COPY'
  | 'UNION'
  | 'INTERSECTION'
  | 'DIFFERENCE'
  | 'FILTER_SLICE';

export interface FilterCriteriaRequest {
  minRating: number | null;
  maxRating: number | null;
  minYear: number | null;
  maxYear: number | null;
  minRuntime: number | null;
  maxRuntime: number | null;
  minVotes: number | null;
  maxVotes: number | null;
  genres: string[];
  mediaTypes: string[];
  keywords: string[];
  excludeSeen: boolean;
  startedOnly: boolean;
  query: string | null;
  quickSearch: string | null;
  originCountries: string[];
  certifications: string[];
  originalLanguages: string[];
  minSeasons: number | null;
  maxSeasons: number | null;
  seriesStatuses: string[];
  excludeSequels: boolean;
  onlyOnMySubscriptions: boolean;
  watchRegion: string | null;
  subscriptions: UserSubscription[];
  includeLists?: string[];
  excludeLists?: string[];
}

export type FilterSliceRequest = FilterCriteriaRequest;

export interface WatchlistOperationRequest {
  mode: WatchlistOperationMode;
  sourceA: string;
  sourceB?: string | null;
  filter?: FilterCriteriaRequest | null;
  targetWatchlistId?: string | null;
  newWatchlistName?: string | null;
  excludedMediaIds?: string[];
}

export interface PreviewMediaItemResponse {
  id: string;
  imdbId: string | null;
  title: string;
  releaseYear: number | null;
  mediaType: string;
  rating: number | null;
  posterPath: string | null;
}

export interface WatchlistOperationPreviewResponse {
  mode: WatchlistOperationMode;
  sourceACount: number;
  sourceBCount: number;
  matchedCount: number;
  newItemCount: number;
  duplicateCount: number;
  truncated: boolean;
  newItems: PreviewMediaItemResponse[];
  duplicateItems: PreviewMediaItemResponse[];
}

export interface WatchlistOperationApplyResponse {
  watchlist: WatchlistResponse;
  createdNewWatchlist: boolean;
  addedMediaIds: string[];
  skippedDuplicateCount: number;
  excludedCount: number;
}

export interface BatchWatchlistItemsResponse {
  watchlistId: string;
  affectedMediaIds: string[];
  totalItems: number;
}
