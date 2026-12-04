package com.starterpack.pack.dto;

public record PackLikeResponseDto(
        Boolean success,
        Integer likeCount,
        Boolean isLiked
) {
    public static PackLikeResponseDto liked(Integer likeCount) {
        return new PackLikeResponseDto(true, likeCount, true);
    }

    public static PackLikeResponseDto unliked(Integer likeCount) {
        return new PackLikeResponseDto(true, likeCount, false);
    }
}
