package com.starterpack.pack.repository;

import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PackRepository extends JpaRepository<Pack, Long> {

    // 지워진 팩(deletedAt)은 여기 메서드들이 걸러 낸다. 엔티티 전체에 걸지 않는 것은 후기가 지워진 팩의 취미를 읽기 때문이다.

    @Query("""
        select distinct p
        from Pack p
        left join fetch p.items
        left join fetch p.category
        left join fetch p.member
        where p.deletedAt is null
        order by p.createdAt desc, p.id desc
    """)
    List<Pack> findAllActive();

    @Query("""
        select distinct p
        from Pack p
        left join fetch p.items
        left join fetch p.category
        left join fetch p.member
        where p.category.id = :categoryId and p.deletedAt is null
        order by p.createdAt desc, p.id desc
    """)
    List<Pack> findAllActiveByCategoryId(@Param("categoryId") Long categoryId);

    @Query("""
        select distinct p
        from Pack p
        left join fetch p.items
        left join fetch p.category
        left join fetch p.member
        where p.id = :id and p.deletedAt is null
    """)
    Optional<Pack> findActiveById(@Param("id") Long id);

    boolean existsByIdAndDeletedAtIsNull(Long id);

    @Modifying
    @Query("UPDATE Pack p SET p.packLikeCount = p.packLikeCount + 1 WHERE p.id = :id")
    void incrementLikeCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Pack p SET p.packLikeCount = CASE WHEN p.packLikeCount > 0 THEN p.packLikeCount - 1 ELSE 0 END WHERE p.id = :id")
    void decrementLikeCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Pack p SET p.packBookmarkCount = p.packBookmarkCount + 1 WHERE p.id = :id")
    void incrementPackBookmarkCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Pack p SET p.packBookmarkCount = CASE WHEN p.packBookmarkCount > 0 THEN p.packBookmarkCount - 1 ELSE 0 END WHERE p.id = :id")
    void decrementPackBookmarkCount(@Param("id") Long id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Pack p SET p.packCommentCount = p.packCommentCount + 1 WHERE p.id = :id")
    void incrementCommentCount(@Param("id") Long id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Pack p
        SET p.packCommentCount =
            CASE WHEN p.packCommentCount > 0 THEN p.packCommentCount - 1 ELSE 0 END
        WHERE p.id = :id
    """)
    void decrementCommentCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Pack p SET p.reviewCount = p.reviewCount + 1 WHERE p.id = :id")
    void incrementReviewCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Pack p SET p.reviewCount = CASE WHEN p.reviewCount > 0 THEN p.reviewCount - 1 ELSE 0 END WHERE p.id = :id")
    void decrementReviewCount(@Param("id") Long id);

    List<Pack> findAllByMemberAndDeletedAtIsNull(Member member);

    /** 그 회원이 좋아요를 누른 팩마다 세는 칸을 하나 줄인다. 좋아요 행을 지우기 전에 부른다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Pack p
        SET p.packLikeCount = CASE WHEN p.packLikeCount > 0 THEN p.packLikeCount - 1 ELSE 0 END
        WHERE p.id IN (SELECT l.pack.id FROM PackLike l WHERE l.member = :member)
    """)
    void decrementLikeCountOfLikedBy(@Param("member") Member member);

    /** 그 회원이 저장한 팩마다 세는 칸을 하나 줄인다. 저장 행을 지우기 전에 부른다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Pack p
        SET p.packBookmarkCount = CASE WHEN p.packBookmarkCount > 0 THEN p.packBookmarkCount - 1 ELSE 0 END
        WHERE p.id IN (SELECT b.pack.id FROM PackBookmark b WHERE b.member = :member)
    """)
    void decrementBookmarkCountOfBookmarkedBy(@Param("member") Member member);
}
