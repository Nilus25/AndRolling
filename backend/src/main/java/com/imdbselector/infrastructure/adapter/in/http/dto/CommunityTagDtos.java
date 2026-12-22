package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.application.port.out.CommunityTagRepository.TagSearchOption;
import com.imdbselector.application.usecase.tag.AttachCommunityTagUseCase;
import com.imdbselector.application.usecase.tag.TitleTagView;
import com.imdbselector.application.usecase.tag.VoteCommunityTagUseCase;

import java.util.List;

public final class CommunityTagDtos {
    private CommunityTagDtos() {
    }

    public record AttachTagRequest(String slug, String label) {
    }

    public record VoteTagRequest(Integer vote) {
    }

    public record CommunityTagOptionResponse(
            String slug,
            String label,
            String source,
            boolean curated,
            int usageCount
    ) {
        public static CommunityTagOptionResponse from(TagSearchOption option) {
            return new CommunityTagOptionResponse(
                    option.slug().value(),
                    option.label(),
                    option.origin().name(),
                    option.curated(),
                    option.usageCount()
            );
        }
    }

    public record AttachTagResponse(
            MediaDetailsDtos.TitleTagResponse tag,
            List<MediaDetailsDtos.TitleTagResponse> tags
    ) {
        public static AttachTagResponse from(AttachCommunityTagUseCase.Result result) {
            return new AttachTagResponse(
                    MediaDetailsDtos.TitleTagResponse.from(result.tag()),
                    result.tags().stream().map(MediaDetailsDtos.TitleTagResponse::from).toList()
            );
        }
    }

    public record VoteTagResponse(
            String slug,
            int voteScore,
            int userVote,
            boolean removed,
            boolean hidden,
            List<MediaDetailsDtos.TitleTagResponse> tags
    ) {
        public static VoteTagResponse from(VoteCommunityTagUseCase.Result result) {
            List<MediaDetailsDtos.TitleTagResponse> tagDtos = result.tags().stream()
                    .map(MediaDetailsDtos.TitleTagResponse::from)
                    .toList();
            return new VoteTagResponse(
                    result.slug(),
                    result.voteScore(),
                    result.userVote(),
                    result.removed(),
                    result.hidden(),
                    tagDtos
            );
        }
    }

    public static MediaDetailsDtos.TitleTagResponse toTitleTagResponse(TitleTagView view) {
        return MediaDetailsDtos.TitleTagResponse.from(view);
    }
}
