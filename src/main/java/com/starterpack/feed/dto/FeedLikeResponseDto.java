package com.starterpack.feed.dto;

public record FeedLikeResponseDto(
        Boolean success,
        Long likeCount,
        Boolean isLiked
) {
    public static FeedLikeResponseDto liked(Long likeCount) {
        return new FeedLikeResponseDto(true, likeCount, true);
    }

    public static FeedLikeResponseDto unliked(Long likeCount) {
        return new FeedLikeResponseDto(true, likeCount, false);
    }
}
