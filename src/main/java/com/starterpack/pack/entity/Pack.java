package com.starterpack.pack.entity;

import com.starterpack.category.entity.Category;
import com.starterpack.hashtag.dto.HashtagUpdateResult;
import com.starterpack.hashtag.entity.Hashtag;
import com.starterpack.hashtag.util.HashtagDiffCalculator;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.dto.PackItemDto;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.DynamicUpdate;

// 바뀐 칸만 쓴다. 모든 칸을 쓰면, 고치는 사이 다른 요청이 올린 세는 칸(좋아요 수 등)을 읽어 둔 옛 값으로 덮는다.
@DynamicUpdate
@Entity
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "pack")
public class Pack {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "name", length = 100, nullable = false)
    private String name;

    @Column(name = "like_count", nullable = false)
    private Integer packLikeCount = 0;

    @Column(name = "bookmark_count", nullable = false)
    private Integer packBookmarkCount = 0;

    @Column(name = "comment_count", nullable = false)
    private Integer packCommentCount = 0;

    @Column(name = "review_count", nullable = false)
    private Integer reviewCount = 0;

    @Column(name = "main_image_url", length = 1000)
    private String mainImageUrl;

    @Column(name = "description", length = 200)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** 지워짐 표시. 지워진 팩은 행이 남고, 후기가 이 팩의 취미를 읽는다. */
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @BatchSize(size = 100)
    @OneToMany(mappedBy = "pack", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<PackItem> items = new ArrayList<>();

    @BatchSize(size = 100)
    @OneToMany(mappedBy = "pack", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("tagOrder ASC")
    private List<PackHashtag> packHashtags = new ArrayList<>();

    @Builder
    public Pack(Category category, Member member, String name,
            String mainImageUrl, String description, List<Hashtag> hashtags) {
        validateCreate(category, member, name);
        this.category = category;
        this.member = member;
        this.name = name;
        this.mainImageUrl = mainImageUrl;
        this.description = description;
        this.packLikeCount = 0;
        this.packBookmarkCount = 0;
        this.packCommentCount = 0;
        this.reviewCount = 0;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = this.createdAt;
        setPackHashtags(hashtags);
    }

    private void validateCreate(Category category, Member member, String name) {
        if (category == null) {
            throw new IllegalArgumentException("Category must not be null");
        }
        if (member == null) {
            throw new IllegalArgumentException("Member must not be null");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Pack name must not be blank");
        }
    }

    // PackItem 관리 메서드
    public void addItem(PackItem item) {
        items.add(item);
        item.setPack(this);
    }

    public void clearItems() {
        items.clear();
    }

    /** 고치기. 본문이 팩 전체를 다시 적으므로 모든 칸을 바꾼다. */
    public void update(Category category, String name, String mainImageUrl, String description,
            List<PackItemDto> itemDtos) {
        this.category = category;
        this.name = name;
        this.mainImageUrl = mainImageUrl;
        this.description = description;
        this.updatedAt = LocalDateTime.now();

        this.clearItems();
        for (PackItemDto dto : itemDtos) {
            this.addItem(dto.toEntity(this));
        }
    }

    public void markDeleted() {
        this.deletedAt = LocalDateTime.now();
    }

    /** 합계는 품목 가격의 합이다. */
    public int totalPrice() {
        return items.stream().mapToInt(PackItem::getPrice).sum();
    }

    // 권한 체크 메서드
    public boolean isOwner(Member member) {
        return member != null && this.member != null
                && this.member.getUserId() != null
                && this.member.getUserId().equals(member.getUserId());
    }

    public List<Hashtag> getHashtags() {
        return this.packHashtags.stream()
                .map(PackHashtag::getHashtag)
                .toList();
    }

    public HashtagUpdateResult updateHashtag(List<Hashtag> newHashtagList) {
        if (newHashtagList == null) {
            return HashtagUpdateResult.EMPTY_RESULT;
        }

        HashtagUpdateResult result = HashtagDiffCalculator.calculateDiff(
                this.getHashtags(),
                newHashtagList
        );

        this.packHashtags.removeIf(packHashtag ->
                result.removed().contains(packHashtag.getHashtag())
        );

        for (PackHashtag existing : this.packHashtags) {
            existing.updateOrder(newHashtagList);
        }

        for (Hashtag toAdd : result.added()) {
            int newOrder = newHashtagList.indexOf(toAdd);
            this.packHashtags.add(new PackHashtag(this, toAdd, newOrder));
        }

        return result;
    }

    private void setPackHashtags(List<Hashtag> hashtags) {
        if (hashtags == null) {
            return;
        }

        this.packHashtags.clear();
        for (int i = 0; i < hashtags.size(); i++) {
            this.packHashtags.add(new PackHashtag(this, hashtags.get(i), i));
        }
    }
}
