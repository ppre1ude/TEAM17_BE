package com.starterpack.feed.entity;

import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

/** 후기. 팩 하나에 딸린 글이다. 취미는 팩에서 읽는다. */
// 바뀐 칸만 쓴다. 모든 칸을 쓰면, 고치는 사이 다른 요청이 올린 세는 칸(좋아요 수 등)을 읽어 둔 옛 값으로 덮는다.
@DynamicUpdate
@Entity
@Table(name="feed")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Feed {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member user;

    /** 팩이 지워져도(deletedAt) 후기는 남아서 이 팩을 가리킨다. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pack_id", nullable = false)
    private Pack pack;

    @Column(length = 500, nullable = false)
    private String description;

    /** 사진은 선택이다. 없으면 null. */
    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "like_count", nullable = false)
    private long likeCount = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Builder
    public Feed(Member user, Pack pack, String description, String imageUrl) {
        this.user = user;
        this.pack = pack;
        this.description = description;
        this.imageUrl = imageUrl;
    }

    public void update(String description, String imageUrl) {
        this.description = description;
        this.imageUrl = imageUrl;
    }

    public void validateOwner(Member member) {
        if (!this.user.getUserId().equals(member.getUserId())) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
    }
}
