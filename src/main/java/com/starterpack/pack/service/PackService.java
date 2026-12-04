package com.starterpack.pack.service;

import com.starterpack.category.entity.Category;
import com.starterpack.category.repository.CategoryRepository;
import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.hashtag.dto.HashtagUpdateResult;
import com.starterpack.hashtag.entity.Hashtag;
import com.starterpack.hashtag.service.HashtagService;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Role;
import com.starterpack.pack.dto.InteractionStatusResponseDto;
import com.starterpack.pack.dto.PackBookmarkResponseDto;
import com.starterpack.pack.dto.PackCreateRequestDto;
import com.starterpack.pack.dto.PackDetailResponseDto;
import com.starterpack.pack.dto.PackItemDto;
import com.starterpack.pack.dto.PackLikeResponseDto;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackBookmark;
import com.starterpack.pack.entity.PackLike;
import com.starterpack.pack.repository.PackBookmarkRepository;
import com.starterpack.pack.repository.PackLikeRepository;
import com.starterpack.pack.repository.PackRepository;
import com.starterpack.s3.service.S3Service;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Service
public class PackService {

    private static final String PHOTO_DIR = "packs";

    private final PackRepository packRepository;
    private final CategoryRepository categoryRepository;
    private final PackLikeRepository packLikeRepository;
    private final PackBookmarkRepository packBookmarkRepository;
    private final EntityManager entityManager;
    private final HashtagService hashtagService;
    private final S3Service s3Service;

    @Transactional(readOnly = true)
    public List<PackDetailResponseDto> getPacks(Member member) {
        return convertPacksToDto(packRepository.findAllActive(), member);
    }

    @Transactional(readOnly = true)
    public List<PackDetailResponseDto> getPacksByCategory(Long categoryId, Member member) {
        return convertPacksToDto(packRepository.findAllActiveByCategoryId(categoryId), member);
    }

    @Transactional(readOnly = true)
    public PackDetailResponseDto getPackDetail(Long id, Member member) {
        Pack pack = findPackById(id);

        if (member == null) {
            return PackDetailResponseDto.forAnonymous(pack);
        }
        boolean isLiked = packLikeRepository.existsByPackAndMember(pack, member);
        boolean isBookmarked = packBookmarkRepository.existsByPackAndMember(pack, member);
        return PackDetailResponseDto.forMember(pack, InteractionStatusResponseDto.of(isLiked, isBookmarked));
    }

    @Transactional
    public Pack create(PackCreateRequestDto req, Member member) {
        Category category = findCategoryById(req.categoryId());
        String mainImageUrl = ownPhotoOrNone(req.mainImageUrl(), member);

        List<Hashtag> hashtags = hashtagService.resolveHashtags(req.hashtagNames());

        Pack pack = Pack.builder()
                .category(category)
                .member(member)
                .name(req.name())
                .mainImageUrl(mainImageUrl)
                .description(req.description())
                .hashtags(hashtags)
                .build();

        for (PackItemDto itemDto : req.items()) {
            pack.addItem(itemDto.toEntity(pack));
        }

        hashtagService.incrementUsageCount(hashtags);

        return packRepository.save(pack);
    }

    @Transactional
    public void update(Long id, PackCreateRequestDto req, Member member) {
        Pack pack = findPackById(id);
        validatePackOwnership(pack, member);

        Category category = findCategoryById(req.categoryId());
        String oldImageUrl = pack.getMainImageUrl();
        String mainImageUrl = ownPhotoOrNone(req.mainImageUrl(), pack.getMember());

        pack.update(category, req.name(), mainImageUrl, req.description(), req.items());

        HashtagUpdateResult result = pack.updateHashtag(hashtagService.resolveHashtags(req.hashtagNames()));
        hashtagService.incrementUsageCount(result.added());
        hashtagService.decrementUsageCount(result.removed());

        if (oldImageUrl != null && !oldImageUrl.equals(mainImageUrl)) {
            deletePhoto(oldImageUrl);
        }
    }

    /** 지워진 팩은 없는 팩과 같다. */
    private Pack findPackById(Long id) {
        return packRepository.findActiveById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.PACK_NOT_FOUND));
    }

    private Category findCategoryById(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "없는 취미입니다."));
    }

    /**
     * 팩에는 작성자가 올린 사진만 넣는다. 남의 사진 주소를 넣고 팩을 지워서 남의 파일을 지우는 것을 막는다.
     * 사진이 없으면 null 로 저장한다.
     */
    private String ownPhotoOrNone(String mainImageUrl, Member author) {
        if (mainImageUrl.isEmpty()) {
            return null;
        }
        if (!s3Service.isOwnFileUrl(mainImageUrl, PHOTO_DIR, author.getUserId())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE, "사진 주소가 올바르지 않습니다.");
        }
        return mainImageUrl;
    }

    // ponytail: 커밋 전에 파일을 지운다. 커밋이 실패하면 행이 없는 파일을 가리킨다. 문제가 되면 커밋 뒤로 옮긴다.
    private void deletePhoto(String fileUrl) {
        s3Service.deleteByFileUrl(fileUrl);
    }

    /** 행을 지우지 않고 지워짐 표시만 남긴다. 그 팩의 후기는 남아서 "삭제된 팩"으로 보인다. */
    @Transactional
    public void delete(Long id, Member member) {
        Pack pack = findPackById(id);
        validatePackOwnership(pack, member);

        hashtagService.decrementUsageCount(pack.getHashtags());
        pack.markDeleted();

        if (pack.getMainImageUrl() != null) {
            deletePhoto(pack.getMainImageUrl());
        }
    }

    @Transactional
    public PackLikeResponseDto togglePackLike(Long id, Member member) {
        Pack pack = findPackById(id);

        int deletedRows = packLikeRepository.deleteByPackAndMember(pack, member);

        if (deletedRows > 0) {
            packRepository.decrementLikeCount(id);
            entityManager.refresh(pack);
            return PackLikeResponseDto.unliked(pack.getPackLikeCount());
        } else {
            packLikeRepository.save(new PackLike(pack, member));
            packRepository.incrementLikeCount(id);
            entityManager.refresh(pack);
            return PackLikeResponseDto.liked(pack.getPackLikeCount());
        }
    }

    @Transactional
    public PackBookmarkResponseDto togglePackBookmark(Long id, Member member) {
        Pack pack = findPackById(id);

        boolean wasBookmarked = packBookmarkRepository.deleteByPackAndMember(pack, member) > 0;

        if (wasBookmarked) {
            packRepository.decrementPackBookmarkCount(id);
        } else {
            packBookmarkRepository.save(new PackBookmark(pack, member));
            packRepository.incrementPackBookmarkCount(id);
        }
        entityManager.refresh(pack);
        return new PackBookmarkResponseDto(!wasBookmarked, pack.getPackBookmarkCount());
    }

    private void validatePackOwnership(Pack pack, Member member) {
        // 관리자이거나 작성자 본인인 경우만 허용
        if (!member.getRole().equals(Role.ADMIN) && !pack.isOwner(member)) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED, "Pack을 수정/삭제할 권한이 없습니다.");
        }
    }

    private List<PackDetailResponseDto> convertPacksToDto(List<Pack> packs, Member member) {
        if (packs.isEmpty()) {
            return List.of();
        }

        if (member == null) {
            return packs.stream()
                    .map(PackDetailResponseDto::forAnonymous)
                    .toList();
        } else {
            List<Long> packIds = packs.stream().map(Pack::getId).toList();

            Set<Long> likedPackIds = packLikeRepository.findPackIdsByMemberAndPackIds(member,
                    packIds);

            Set<Long> bookmarkedPackIds = packBookmarkRepository.findPackIdsByMemberAndPackIds(
                    member, packIds);

            return packs.stream()
                    .map(pack -> {
                        boolean isLiked = likedPackIds.contains(pack.getId());
                        boolean isBookmarked = bookmarkedPackIds.contains(pack.getId());
                        return PackDetailResponseDto.forMember(
                                pack,
                                InteractionStatusResponseDto.of(isLiked, isBookmarked)
                        );
                    })
                    .toList();
        }
    }

    /** 그 회원의 팩 좋아요와 저장을 모두 지우고 세는 칸을 줄인다(지워진 팩의 것도 지운다). 데모 계정을 되돌릴 때 쓴다. */
    @Transactional
    public void clearInteractions(Member member) {
        packRepository.decrementLikeCountOfLikedBy(member);
        packLikeRepository.deleteAllByMember(member);
        packRepository.decrementBookmarkCountOfBookmarkedBy(member);
        packBookmarkRepository.deleteAllByMember(member);
    }
}
