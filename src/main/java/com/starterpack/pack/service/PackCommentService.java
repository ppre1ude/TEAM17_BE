package com.starterpack.pack.service;

import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Role;
import com.starterpack.pack.dto.PackCommentAddRequestDto;
import com.starterpack.pack.dto.PackCommentLikeResponseDto;
import com.starterpack.pack.dto.PackCommentResponseDto;
import com.starterpack.pack.dto.PackCommentUpdateRequestDto;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackComment;
import com.starterpack.pack.entity.PackCommentLike;
import com.starterpack.pack.repository.PackCommentLikeRepository;
import com.starterpack.pack.repository.PackCommentRepository;
import com.starterpack.pack.repository.PackRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PackCommentService {

    private final PackRepository packRepository;
    private final PackCommentRepository packCommentRepository;
    private final PackCommentLikeRepository packCommentLikeRepository;
    private final EntityManager entityManager;

    @Transactional
    public PackCommentResponseDto addComment(Long packId, Member member, PackCommentAddRequestDto req) {
        Pack pack = packRepository.findActiveById(packId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PACK_NOT_FOUND));

        PackComment comment;
        if (req.parentId() == null) {
            comment = PackComment.createRoot(pack, member, req.content().trim());
        } else {
            PackComment parent = packCommentRepository.findById(req.parentId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST));
            if (!parent.getPack().getId().equals(pack.getId())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST);
            }
            comment = PackComment.createReply(pack, member, req.content().trim(), parent);
        }

        PackComment saved = packCommentRepository.save(comment);
        packRepository.incrementCommentCount(packId);
        return PackCommentResponseDto.from(saved, true, false);
    }

    /** 지워진 팩의 댓글은 어디에도 나오지 않는다. 로그인 안 했으면(member 가 null) isMine·isLiked 는 거짓이다. */
    public Page<PackCommentResponseDto> getComments(Long packId, Member member, Pageable pageable) {
        if (!packRepository.existsByIdAndDeletedAtIsNull(packId)) {
            throw new BusinessException(ErrorCode.PACK_NOT_FOUND);
        }
        // 순서는 여기서 정한다. 요청의 sort 를 따르면 없는 칸은 500, 작성자의 이메일 같은 칸은 순서로 샌다.
        Page<PackComment> page = packCommentRepository.findVisibleByPackId(packId, PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), Sort.by("createdAt", "id")));

        List<Long> commentIds = page.getContent().stream().map(PackComment::getId).toList();
        Set<Long> likedIds = member == null || commentIds.isEmpty()
                ? Set.of()
                : packCommentLikeRepository.findCommentIdsByMemberAndCommentIds(member, commentIds);

        return page.map(c -> PackCommentResponseDto.from(c, isOwner(member, c), likedIds.contains(c.getId())));
    }

    /** 댓글 소프트 삭제 (작성자 또는 관리자) */
    @Transactional
    public void deleteComment(Long commentId, Member member) {
        PackComment comment = packCommentRepository.findById(commentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));

        if (!isOwner(member, comment) && !isAdmin(member)) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
        if (comment.isDeleted()) {
            return; // 멱등성
        }

        Long packId = comment.getPack().getId();
        comment.softDelete();
        packRepository.decrementCommentCount(packId);
    }

    @Transactional
    public PackCommentResponseDto updateComment(Long commentId, Member member, PackCommentUpdateRequestDto requestDto) {
        PackComment comment = packCommentRepository.findById(commentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));

        if (comment.isDeleted()) {
            throw new BusinessException(ErrorCode.COMMENT_ALREADY_DELETED);
        }

        comment.validateOwner(member);
        comment.updateContent(requestDto.content());

        return PackCommentResponseDto.from(comment, true,
                packCommentLikeRepository.existsByCommentAndMember(comment, member));
    }

    /** 없는 댓글, 지운 댓글, 지워진 팩의 댓글은 모두 없는 댓글이다. */
    @Transactional
    public PackCommentLikeResponseDto toggleLike(Long commentId, Member member) {
        PackComment comment = packCommentRepository.findById(commentId)
                .filter(c -> !c.isDeleted() && c.getPack().getDeletedAt() == null)
                .orElseThrow(() -> new BusinessException(ErrorCode.COMMENT_NOT_FOUND));

        boolean wasLiked = packCommentLikeRepository.deleteByCommentAndMember(comment, member) > 0;

        if (wasLiked) {
            packCommentRepository.decrementLikeCount(commentId);
        } else {
            packCommentLikeRepository.save(new PackCommentLike(comment, member));
            packCommentRepository.incrementLikeCount(commentId);
        }
        entityManager.refresh(comment);
        return new PackCommentLikeResponseDto(comment.getLikeCount(), !wasLiked);
    }

    /** 그 회원의 댓글 좋아요를 모두 지우고 세는 칸을 줄인다. 데모 계정을 되돌릴 때 쓴다. */
    @Transactional
    public void clearLikes(Member member) {
        packCommentRepository.decrementLikeCountOfLikedBy(member);
        packCommentLikeRepository.deleteAllByMember(member);
    }

    private static boolean isOwner(Member member, PackComment comment) {
        return member != null && comment.getAuthor().getUserId().equals(member.getUserId());
    }

    private static boolean isAdmin(Member member) {
        return member != null && member.getRole() == Role.ADMIN;
    }
}
