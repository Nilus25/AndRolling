import type {
  AccountImportReportResponse,
  AdminCommunityTagsResponse,
  AdminMergeTagsResponse,
  AdminOverviewResponse,
  AdminRoomModerationResponse,
  AdminTagSourceFilter,
  AdminTagStatusFilter,
  AdminUserResponse,
  AttachTitleTagResponse,
  BatchWatchlistItemsResponse,
  CatalogBrowseResponse,
  CatalogSearchResponse,
  CatalogSyncReportResponse,
  CatalogTypeFilter,
  CommunityTagOptionResponse,
  CreateLiveWatchlistRequest,
  DirectShareRecipientResponse,
  FilterMetadata,
  FilterState,
  FriendSummaryResponse,
  ImdbRatingsImportReportResponse,
  LetterboxdImportJobStatusResponse,
  LetterboxdImportOptionsPayload,
  LetterboxdImportPreviewResponse,
  MediaDetailsResponse,
  MediaReviewsResponse,
  PagedWatchlistItemsResponse,
  PublicTagTreeNodeResponse,
  PublicWatchlistSearchResponse,
  PublicWatchlistSort,
  QueryFlavor,
  ReviewResponse,
  ResolveSuggestionResponse,
  SelectionResponse,
  SendFriendRequestResponse,
  SocialOverviewResponse,
  SortBy,
  SortDirection,
  SuggestionResolutionAction,
  SuggestionStatus,
  TelemetryRange,
  TelemetrySummaryResponse,
  ToggleWatchlistLikeResponse,
  UpdateLiveWatchlistRequest,
  UpsertReviewRequest,
  UserDetailsResponse,
  UserResponse,
  UserRole,
  UserSubscription,
  VoteTitleTagResponse,
  VoteToggleResponse,
  WatchProviderOption,
  WatchStatus,
  WatchlistCommentResponse,
  WatchlistCreatorReviewResponse,
  WatchlistImportPreviewResponse,
  WatchlistLibraryResponse,
  WatchlistOperationApplyResponse,
  WatchlistOperationPreviewResponse,
  WatchlistOperationRequest,
  WatchlistResponse,
  WatchlistRoomResponse,
  WatchlistShareRole,
  WatchlistSuggestionResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
  WatchlistUpdateApplyOptions,
  WatchlistUpdatePreviewResponse,
  WatchlistVisibility,
} from '../types/api';

export interface WatchlistPatchPayload {
  name?: string;
  visibility?: WatchlistVisibility;
  tagSlugs?: string[];
  tagLinks?: WatchlistTagLinkResponse[];
  roomsEnabled?: boolean;
}

export interface ApiClient {
  getFilterMetadata(signal?: AbortSignal): Promise<FilterMetadata>;
  getWatchProviders(region?: string, signal?: AbortSignal): Promise<WatchProviderOption[]>;
  register(username: string, password: string): Promise<UserDetailsResponse>;
  login(username: string, password: string): Promise<UserDetailsResponse>;
  logout(): Promise<void>;
  me(signal?: AbortSignal): Promise<UserDetailsResponse>;
  updatePreferences(queryFlavor?: QueryFlavor, watchRegion?: string | null): Promise<UserResponse>;
  updateSubscriptions(subscriptions: UserSubscription[]): Promise<UserResponse>;
  changePassword(currentPassword: string, newPassword: string): Promise<void>;
  fetchUserExport(signal?: AbortSignal): Promise<{ blob: Blob; filename: string }>;
  previewAccountImport(file: File, overwriteConflicts?: boolean): Promise<AccountImportReportResponse>;
  importAccountBackup(file: File, overwriteConflicts?: boolean): Promise<AccountImportReportResponse>;
  previewImdbRatingsImport(file: File, overwriteConflicts?: boolean): Promise<ImdbRatingsImportReportResponse>;
  importImdbRatings(file: File, overwriteConflicts?: boolean): Promise<ImdbRatingsImportReportResponse>;
  previewLetterboxdImport(
    file: File,
    options?: Partial<LetterboxdImportOptionsPayload>,
  ): Promise<LetterboxdImportPreviewResponse>;
  startLetterboxdImport(
    file: File,
    options: LetterboxdImportOptionsPayload,
  ): Promise<LetterboxdImportJobStatusResponse>;
  getActiveLetterboxdImportJob(signal?: AbortSignal): Promise<LetterboxdImportJobStatusResponse | null>;
  getLetterboxdImportJob(jobId: string, signal?: AbortSignal): Promise<LetterboxdImportJobStatusResponse>;
  setWatchStatus(mediaId: string, status: WatchStatus): Promise<UserResponse>;
  clearWatchStatus(mediaId: string): Promise<UserResponse>;
  getMediaDetails(mediaId: string, region?: string, signal?: AbortSignal): Promise<MediaDetailsResponse>;
  browseCatalog(
    options?: { type?: CatalogTypeFilter; offset?: number; limit?: number; filter?: FilterState },
    signal?: AbortSignal,
  ): Promise<CatalogBrowseResponse>;
  searchCatalog(
    query: string,
    limit?: number,
    signal?: AbortSignal,
    options?: { type?: CatalogTypeFilter; includeTmdb?: boolean; offset?: number; filter?: FilterState },
  ): Promise<CatalogSearchResponse>;
  resolveTmdbMedia(
    tmdbId: number,
    mediaType: string,
    region?: string,
    signal?: AbortSignal,
  ): Promise<MediaDetailsResponse>;
  syncMediaWatchlists(mediaId: string, watchlistIds: string[]): Promise<{ watchlistIds: string[] }>;
  searchCommunityTags(
    query: string,
    limit?: number,
    signal?: AbortSignal,
  ): Promise<CommunityTagOptionResponse[]>;
  attachTitleTag(
    mediaId: string,
    payload: { slug?: string; label?: string },
  ): Promise<AttachTitleTagResponse>;
  voteTitleTag(
    mediaId: string,
    slug: string,
    vote: -1 | 0 | 1,
  ): Promise<VoteTitleTagResponse>;
  createEmptyWatchlist(name: string): Promise<WatchlistResponse>;
  createLiveWatchlist(payload: CreateLiveWatchlistRequest): Promise<WatchlistResponse>;
  updateLiveWatchlist(watchlistId: string, payload: UpdateLiveWatchlistRequest): Promise<WatchlistResponse>;
  addWatchlistItem(watchlistId: string, mediaId: string): Promise<{ added: boolean }>;
  removeWatchlistItem(watchlistId: string, mediaId: string): Promise<void>;
  getMediaReviews(mediaId: string, signal?: AbortSignal): Promise<MediaReviewsResponse>;
  createReview(mediaId: string, payload: UpsertReviewRequest): Promise<ReviewResponse>;
  updateReview(reviewId: string, payload: UpsertReviewRequest): Promise<ReviewResponse>;
  deleteReview(reviewId: string): Promise<void>;
  deleteUserRating(mediaId: string): Promise<void>;
  listPublicWatchlists(signal?: AbortSignal, officialOnly?: boolean): Promise<WatchlistResponse[]>;
  previewWatchlistImport(
    file: File,
    options?: { applyPersonalData?: boolean; overwriteConflicts?: boolean },
  ): Promise<WatchlistImportPreviewResponse>;
  importWatchlist(
    name: string,
    file: File,
    options?: { applyPersonalData?: boolean; overwriteConflicts?: boolean },
  ): Promise<WatchlistResponse>;
  previewWatchlistCsv(watchlistId: string, file: File): Promise<WatchlistUpdatePreviewResponse>;
  updateWatchlistCsv(
    watchlistId: string,
    file: File,
    options?: WatchlistUpdateApplyOptions,
  ): Promise<WatchlistResponse>;
  updateWatchlist(watchlistId: string, patch: WatchlistPatchPayload): Promise<WatchlistResponse>;
  changeVisibility(watchlistId: string, visibility: WatchlistVisibility): Promise<WatchlistResponse>;
  subscribeByCode(shareCode: string): Promise<void>;
  subscribePublic(watchlistId: string): Promise<void>;
  unsubscribe(watchlistId: string): Promise<void>;
  getSocialOverview(signal?: AbortSignal): Promise<SocialOverviewResponse>;
  sendFriendRequest(identifier: string): Promise<SendFriendRequestResponse>;
  acceptFriendRequest(requesterUserId: string): Promise<FriendSummaryResponse>;
  declineFriendRequest(requesterUserId: string): Promise<void>;
  removeFriendship(otherUserId: string): Promise<void>;
  regenerateFriendCode(): Promise<{ friendCode: string }>;
  listWatchlistDirectShares(
    watchlistId: string,
    signal?: AbortSignal,
  ): Promise<DirectShareRecipientResponse[]>;
  shareWatchlistWithFriend(
    watchlistId: string,
    friendUserId: string,
    role?: WatchlistShareRole,
  ): Promise<void>;
  updateWatchlistDirectShareRole(
    watchlistId: string,
    recipientUserId: string,
    role: WatchlistShareRole,
  ): Promise<void>;
  revokeWatchlistDirectShare(watchlistId: string, recipientUserId: string): Promise<void>;
  leaveDirectSharedWatchlist(watchlistId: string): Promise<void>;
  getWatchlistCreatorReview(
    watchlistId: string,
    mediaId: string,
    signal?: AbortSignal,
  ): Promise<WatchlistCreatorReviewResponse | null>;
  getWatchlistRoom(
    watchlistId: string,
    options?: {
      status?: SuggestionStatus | 'ALL';
      suggestionsLimit?: number;
      suggestionsOffset?: number;
      commentsLimit?: number;
      commentsOffset?: number;
    },
    signal?: AbortSignal,
  ): Promise<WatchlistRoomResponse>;
  setWatchlistRoomsEnabled(
    watchlistId: string,
    roomsEnabled: boolean,
  ): Promise<{ watchlistId: string; roomsEnabled: boolean }>;
  createWatchlistSuggestion(
    watchlistId: string,
    payload: { mediaId?: string | null; tmdbId?: number | null; mediaType?: string | null; note?: string | null },
  ): Promise<WatchlistSuggestionResponse>;
  toggleSuggestionVote(watchlistId: string, suggestionId: string): Promise<VoteToggleResponse>;
  resolveWatchlistSuggestion(
    watchlistId: string,
    suggestionId: string,
    action: SuggestionResolutionAction,
    removeItemOnReopen?: boolean,
  ): Promise<ResolveSuggestionResponse>;
  deleteWatchlistSuggestion(watchlistId: string, suggestionId: string): Promise<void>;
  createWatchlistComment(watchlistId: string, body: string): Promise<WatchlistCommentResponse>;
  updateWatchlistComment(
    watchlistId: string,
    commentId: string,
    body: string,
  ): Promise<WatchlistCommentResponse>;
  deleteWatchlistComment(watchlistId: string, commentId: string): Promise<void>;
  deleteWatchlist(watchlistId: string): Promise<void>;
  getWatchlistLibrary(signal?: AbortSignal): Promise<WatchlistLibraryResponse>;
  searchPublicWatchlists(
    q: string,
    tag?: string,
    limit?: number,
    offset?: number,
    signal?: AbortSignal,
    options?: { sort?: PublicWatchlistSort; cursor?: string | null },
  ): Promise<PublicWatchlistSearchResponse>;
  getPublicTagTree(signal?: AbortSignal): Promise<PublicTagTreeNodeResponse[]>;
  toggleWatchlistLike(watchlistId: string): Promise<ToggleWatchlistLikeResponse>;
  searchWatchlistTags(query: string, limit?: number, signal?: AbortSignal): Promise<WatchlistTagResponse[]>;
  renameWatchlist(watchlistId: string, name: string): Promise<WatchlistResponse>;
  restoreWatchlist(watchlistId: string): Promise<WatchlistResponse>;
  cloneWatchlist(watchlistId: string): Promise<WatchlistResponse>;
  pinWatchlist(watchlistId: string): Promise<void>;
  unpinWatchlist(watchlistId: string): Promise<void>;
  setWatchlistTags(
    watchlistId: string,
    tagSlugs: string[],
    tagLinks?: WatchlistTagLinkResponse[],
  ): Promise<WatchlistResponse>;
  previewWatchlistOperation(
    payload: WatchlistOperationRequest,
    signal?: AbortSignal,
  ): Promise<WatchlistOperationPreviewResponse>;
  applyWatchlistOperation(
    payload: WatchlistOperationRequest,
  ): Promise<WatchlistOperationApplyResponse>;
  patchWatchlistItems(
    watchlistId: string,
    payload: { add?: string[]; remove?: string[] },
  ): Promise<BatchWatchlistItemsResponse>;
  getWatchlistItems(
    watchlistId: string,
    filter: FilterState,
    sortBy?: SortBy,
    sortDir?: SortDirection,
    page?: number,
    size?: number,
    quickSearch?: string,
    signal?: AbortSignal,
  ): Promise<PagedWatchlistItemsResponse>;
  exportWatchlistCsv(
    watchlistId: string,
    filter: FilterState,
    sortBy?: SortBy,
    sortDir?: SortDirection,
    quickSearch?: string,
    signal?: AbortSignal,
  ): Promise<{ blob: Blob; filename: string }>;
  selectRandom(watchlistId: string, filter: FilterState): Promise<SelectionResponse>;
  getAdminOverview(signal?: AbortSignal): Promise<AdminOverviewResponse>;
  listAdminUsers(signal?: AbortSignal): Promise<AdminUserResponse[]>;
  updateAdminUserRole(userId: string, role: UserRole): Promise<void>;
  resetAdminUserPassword(userId: string, newPassword: string): Promise<void>;
  deleteAdminUser(userId: string): Promise<void>;
  listOfficialWatchlistsAdmin(signal?: AbortSignal): Promise<WatchlistResponse[]>;
  createOfficialWatchlist(name: string, file: File): Promise<WatchlistResponse>;
  previewOfficialWatchlistCsv(watchlistId: string, file: File): Promise<WatchlistUpdatePreviewResponse>;
  updateOfficialWatchlistCsv(
    watchlistId: string,
    file: File,
    options?: Pick<WatchlistUpdateApplyOptions, 'excludeAddedIds' | 'keepRemovedIds'>,
  ): Promise<WatchlistResponse>;
  renameOfficialWatchlist(watchlistId: string, name: string): Promise<WatchlistResponse>;
  setAdminOfficialWatchlistTags(
    watchlistId: string,
    tagSlugs: string[],
    tagLinks?: WatchlistTagLinkResponse[],
  ): Promise<WatchlistResponse>;
  listAdminCuratedTags(signal?: AbortSignal): Promise<WatchlistTagResponse[]>;
  createAdminTag(label: string, curated: boolean): Promise<WatchlistTagResponse>;
  setAdminTagCurated(slug: string, curated: boolean): Promise<WatchlistTagResponse>;
  deleteOfficialWatchlist(watchlistId: string): Promise<void>;
  reseedOfficialWatchlists(): Promise<WatchlistResponse[]>;
  triggerCatalogSync(): Promise<CatalogSyncReportResponse>;
  getAdminTelemetrySummary(
    range: TelemetryRange,
    route?: string,
    device?: string,
    signal?: AbortSignal,
  ): Promise<TelemetrySummaryResponse>;
  listAdminRoomModeration(
    options?: { watchlistId?: string; status?: SuggestionStatus | 'ALL'; limit?: number; offset?: number },
    signal?: AbortSignal,
  ): Promise<AdminRoomModerationResponse>;
  deleteAdminRoomComment(commentId: string): Promise<void>;
  deleteAdminRoomSuggestion(suggestionId: string): Promise<void>;
  moderateAdminOfficialSuggestion(
    suggestionId: string,
    action: SuggestionResolutionAction,
  ): Promise<ResolveSuggestionResponse>;
  listAdminCommunityTags(
    options?: {
      source?: AdminTagSourceFilter;
      status?: AdminTagStatusFilter;
      q?: string;
      limit?: number;
      offset?: number;
    },
    signal?: AbortSignal,
  ): Promise<AdminCommunityTagsResponse>;
  unlinkAdminTitleTag(mediaId: string, slug: string): Promise<void>;
  setAdminTagBlocked(slug: string, blocked: boolean): Promise<WatchlistTagResponse>;
  deleteAdminCommunityTag(slug: string): Promise<void>;
  mergeAdminCommunityTags(sourceSlug: string, targetSlug: string): Promise<AdminMergeTagsResponse>;
}
