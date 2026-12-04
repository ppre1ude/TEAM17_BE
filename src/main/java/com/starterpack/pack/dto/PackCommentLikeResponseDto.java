package com.starterpack.pack.dto;

public record PackCommentLikeResponseDto(
        int likeCount,
        boolean isLiked
) {
}
