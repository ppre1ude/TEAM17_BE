package com.starterpack.pack.dto;

public record PackBookmarkResponseDto(
        Boolean isBookmarked,
        Integer bookmarkCount
) {
}
