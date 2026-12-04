package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.SetWatchlistTagsUseCase.TagLinkInput;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTagHierarchy;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class SetOfficialWatchlistTagsAdminUseCase {
    private final UserRepository userRepository;
    private final WatchlistRepository watchlistRepository;
    private final WatchlistTagRepository tagRepository;
    private final TransactionPort transactionPort;

    public SetOfficialWatchlistTagsAdminUseCase(
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            WatchlistTagRepository tagRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public WatchlistSummary execute(
            UserId actorId,
            WatchlistId watchlistId,
            List<String> rawSlugs,
            List<TagLinkInput> rawLinks
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        AdminAuthorization.requireAdmin(userRepository, actorId);

        List<TagSlug> slugs = new ArrayList<>();
        if (rawSlugs != null) {
            for (String raw : rawSlugs) {
                slugs.add(TagSlug.of(raw));
            }
        }
        List<TagLink> links = new ArrayList<>();
        if (rawLinks != null) {
            for (TagLinkInput rawLink : rawLinks) {
                if (rawLink != null) {
                    links.add(new TagLink(TagSlug.of(rawLink.parentSlug()), TagSlug.of(rawLink.childSlug())));
                }
            }
        }
        WatchlistTagHierarchy hierarchy = new WatchlistTagHierarchy(slugs, links);

        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = watchlistRepository.findById(watchlistId)
                    .orElseThrow(() -> new ResourceNotFoundException("Watchlist not found"));
            if (!watchlist.official()) {
                throw new ForbiddenException("Only official watchlist tags can be managed from this endpoint");
            }
            tagRepository.replaceTags(watchlistId, hierarchy.tags(), hierarchy.links());
            List<Tag> updatedTags = tagRepository.findTagsByWatchlistId(watchlistId);
            List<TagLink> updatedLinks = tagRepository.findTagLinksByWatchlistId(watchlistId);
            return WatchlistSummary.from(
                    watchlist,
                    false,
                    SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME,
                    false,
                    updatedTags,
                    updatedLinks
            );
        });
    }
}
