package com.starterpack.feed.service;

import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.feed.dto.FeedCreateRequestDto;
import com.starterpack.feed.dto.FeedLikeResponseDto;
import com.starterpack.feed.dto.FeedResponseDto;
import com.starterpack.feed.dto.FeedUpdateRequestDto;
import com.starterpack.feed.entity.Feed;
import com.starterpack.feed.entity.FeedLike;
import com.starterpack.feed.repository.FeedLikeRepository;
import com.starterpack.feed.repository.FeedRepository;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Role;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.repository.PackRepository;
import com.starterpack.s3.service.S3Service;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FeedService {

    private static final String PHOTO_DIR = "feed";

    private final FeedRepository feedRepository;
    private final PackRepository packRepository;
    private final FeedLikeRepository feedLikeRepository;
    private final EntityManager entityManager;
    private final S3Service s3Service;

    /** 후기는 지워지지 않은 팩에만 쓴다. */
    @Transactional
    public FeedResponseDto addFeed(Member member, FeedCreateRequestDto createDto) {
        Pack pack = packRepository.findActiveById(createDto.packId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PACK_NOT_FOUND));

        Feed feed = feedRepository.save(Feed.builder()
                .user(member)
                .pack(pack)
                .description(createDto.description())
                .imageUrl(ownPhotoOrNone(createDto.imageUrl(), member))
                .build());
        packRepository.incrementReviewCount(pack.getId());

        return FeedResponseDto.of(feed, false);
    }

    @Transactional(readOnly = true)
    public FeedResponseDto getFeed(Member member, Long feedId) {
        Feed feed = getFeedByIdWithDetails(feedId);

        return FeedResponseDto.of(feed, feedLikeRepository.existsByFeedAndMember(feed, member));
    }

    /** 언제나 최신순이다. 요청의 정렬은 받지 않는다. 로그인 안 했으면(member 가 null) isLiked 는 거짓이다. */
    @Transactional(readOnly = true)
    public Page<FeedResponseDto> getFeeds(Member member, Long packId, Long categoryId, Long memberId,
            Pageable pageable) {
        Page<Feed> feedPage = feedRepository.search(packId, categoryId, memberId,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));

        List<Long> feedIds = feedPage.getContent().stream().map(Feed::getId).toList();
        Set<Long> likedFeedIds = member == null || feedIds.isEmpty()
                ? Set.of()
                : feedLikeRepository.findFeedIdsByMemberAndFeedIds(member, feedIds);

        return feedPage.map(feed -> FeedResponseDto.of(feed, likedFeedIds.contains(feed.getId())));
    }

    @Transactional
    public void updateFeed(Long feedId, Member member, FeedUpdateRequestDto updateDto) {
        Feed feed = getFeedByIdWithDetails(feedId);

        feed.validateOwner(member);

        String oldImageUrl = feed.getImageUrl();
        String imageUrl = updateDto.imageUrl() == null
                ? oldImageUrl
                : ownPhotoOrNone(updateDto.imageUrl(), feed.getUser());

        feed.update(updateDto.description(), imageUrl);

        if (oldImageUrl != null && !oldImageUrl.equals(imageUrl)) {
            deletePhoto(oldImageUrl);
        }
    }

    @Transactional
    public void deleteFeed(Long feedId, Member member) {
        Feed feed = getFeedByIdWithDetails(feedId);

        // 관리자는 남의 후기도 내릴 수 있다. 고치는 것은 작성자만 한다.
        if (member.getRole() != Role.ADMIN) {
            feed.validateOwner(member);
        }

        feedRepository.delete(feed);
        packRepository.decrementReviewCount(feed.getPack().getId());

        if (feed.getImageUrl() != null) {
            deletePhoto(feed.getImageUrl());
        }
    }

    @Transactional
    public FeedLikeResponseDto toggleFeedLike(Long feedId, Member liker) {
        Feed feed = getFeedById(feedId);

        int deletedRows = feedLikeRepository.deleteByFeedAndMember(feed, liker);

        if (deletedRows > 0) {
            feedRepository.decrementLikeCount(feedId);
            entityManager.refresh(feed);
            return FeedLikeResponseDto.unliked(feed.getLikeCount());

        } else {
            feedLikeRepository.save(new FeedLike(feed, liker));
            feedRepository.incrementLikeCount(feedId);
            entityManager.refresh(feed);
            return FeedLikeResponseDto.liked(feed.getLikeCount());
        }
    }

    /** 그 회원의 후기 좋아요를 모두 지우고 세는 칸을 줄인다. 데모 계정을 되돌릴 때 쓴다. */
    @Transactional
    public void clearLikes(Member member) {
        feedRepository.decrementLikeCountOfLikedBy(member);
        feedLikeRepository.deleteAllByMember(member);
    }

    @Transactional(readOnly = true)
    public Page<Feed> getFeedsForAdmin(Pageable pageable) {
        return feedRepository.findAll(pageable);
    }

    /**
     * 후기에는 작성자가 올린 사진만 넣는다. 남의 사진 주소를 넣고 후기를 지워서 남의 파일을 지우는 것을 막는다.
     * 사진이 없으면 null 로 저장한다.
     */
    private String ownPhotoOrNone(String imageUrl, Member author) {
        if (imageUrl.isEmpty()) {
            return null;
        }
        if (!s3Service.isOwnFileUrl(imageUrl, PHOTO_DIR, author.getUserId())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "사진 주소가 올바르지 않습니다.");
        }
        return imageUrl;
    }

    // ponytail: 커밋 전에 파일을 지운다. 커밋이 실패하면 행이 없는 파일을 가리킨다. 문제가 되면 커밋 뒤로 옮긴다.
    private void deletePhoto(String fileUrl) {
        s3Service.deleteByFileUrl(fileUrl);
    }

    private Feed getFeedByIdWithDetails(Long feedId) {
        return feedRepository.findWithDetailsById(feedId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FEED_NOT_FOUND));
    }

    private Feed getFeedById(Long feedId) {
        return feedRepository.findById(feedId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FEED_NOT_FOUND));
    }
}
