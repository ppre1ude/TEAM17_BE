package com.starterpack.feed.dto;

import com.starterpack.feed.entity.Feed;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 계약의 "후기". feedType, hashtags, commentCount, bookmarkCount, isBookmarked 는 화면 계약에 남아 있어서
 * 보내지만 값은 언제나 같다.
 */
public record FeedResponseDto(
        Long feedId,
        Long packId,
        String description,
        String imageUrl,
        String feedType,
        List<String> hashtags,
        long likeCount,
        int commentCount,
        int bookmarkCount,
        LocalDateTime createdAt,
        AuthorResponseDto author,
        CategoryResponseDto category,
        boolean packDeleted,
        boolean isLiked,
        boolean isBookmarked
) {
    public static FeedResponseDto of(Feed feed, boolean isLiked) {
        return new FeedResponseDto(
                feed.getId(),
                feed.getPack().getId(),
                feed.getDescription(),
                feed.getImageUrl() == null ? "" : feed.getImageUrl(),
                "REVIEW",
                List.of(),
                feed.getLikeCount(),
                0,
                0,
                feed.getCreatedAt(),
                AuthorResponseDto.from(feed.getUser()),
                CategoryResponseDto.from(feed.getPack().getCategory()),
                feed.getPack().getDeletedAt() != null,
                isLiked,
                false
        );
    }
}
