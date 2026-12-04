package com.starterpack.pack.dto;

import com.starterpack.hashtag.dto.HashtagResponseDto;
import com.starterpack.pack.entity.Pack;
import java.time.LocalDateTime;
import java.util.List;

/** 계약의 "팩". 목록의 원소, 상세, 만들기·고치기 응답이 모두 이 모양이다. */
public record PackDetailResponseDto(
        Long id,
        String name,
        String description,
        Long categoryId,
        String categoryName,
        Integer price,
        String mainImageUrl,
        List<PackItemDto> items,
        List<HashtagResponseDto> hashtags,
        Integer likeCount,
        Integer bookmarkCount,
        Integer commentCount,
        Integer reviewCount,
        String authorNickname,
        String authorProfileImageUrl,
        Long memberId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        InteractionStatusResponseDto interactionStatusResponseDto
) {
    public PackDetailResponseDto(Pack pack, InteractionStatusResponseDto status) {
        this(
                pack.getId(),
                pack.getName(),
                pack.getDescription() == null ? "" : pack.getDescription(),
                pack.getCategory().getId(),
                pack.getCategory().getName(),
                pack.totalPrice(),
                pack.getMainImageUrl() == null ? "" : pack.getMainImageUrl(),
                pack.getItems().stream()
                        .map(PackItemDto::from)
                        .toList(),
                pack.getHashtags().stream()
                        .map(HashtagResponseDto::from)
                        .toList(),
                pack.getPackLikeCount(),
                pack.getPackBookmarkCount(),
                pack.getPackCommentCount(),
                pack.getReviewCount(),
                pack.getMember().displayName(),
                pack.getMember().displayProfileImageUrl(),
                pack.getMember().getUserId(),
                pack.getCreatedAt(),
                pack.getUpdatedAt(),
                status
        );
    }

    public static PackDetailResponseDto forAnonymous(Pack pack) {
        return new PackDetailResponseDto(pack, InteractionStatusResponseDto.anonymousStatus());
    }

    public static PackDetailResponseDto forMember(Pack pack, InteractionStatusResponseDto status) {
        return new PackDetailResponseDto(pack, status);
    }
}
