package com.starterpack.pack.dto;

import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.PackComment;
import java.time.LocalDateTime;

/** 계약의 "댓글". 지운 댓글은 행이 남고 content 가 빈 글자다. */
public record PackCommentResponseDto(
        Long id,
        Long parentId,
        String content,
        boolean isDeleted,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        AuthorInfo author,
        boolean isMine,
        int likeCount,
        boolean isLiked
) {
    public static PackCommentResponseDto from(PackComment entity, boolean isMine, boolean isLiked) {
        Member author = entity.getAuthor();

        return new PackCommentResponseDto(
                entity.getId(),
                entity.getParent() != null ? entity.getParent().getId() : null,
                entity.isDeleted() ? "" : entity.getContent(),
                entity.isDeleted(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                new AuthorInfo(
                        author.getUserId(),
                        author.displayName(),
                        author.displayProfileImageUrl()
                ),
                isMine,
                entity.getLikeCount(),
                isLiked
        );
    }

    public record AuthorInfo(Long id, String name, String profileImageUrl) {}
}
