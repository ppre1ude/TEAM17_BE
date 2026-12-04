package com.starterpack.feed.repository;

import java.util.List;
import com.starterpack.feed.entity.Feed;
import com.starterpack.member.entity.Member;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface FeedRepository extends JpaRepository<Feed, Long> {
    @EntityGraph(attributePaths = {"user", "pack", "pack.category"})
    Optional<Feed> findWithDetailsById(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = {"user", "pack"})
    Page<Feed> findAll(Pageable pageable);

    /**
     * 팩, 취미, 쓴 회원으로 거른다(null 이면 거르지 않는다). 언제나 최신순이다.
     * 취미는 팩의 취미다. 지워진 팩의 후기도 나온다.
     */
    @Query(value = """
        select f
        from Feed f
        join fetch f.user
        join fetch f.pack p
        join fetch p.category
        where (:packId is null or p.id = :packId)
          and (:categoryId is null or p.category.id = :categoryId)
          and (:memberId is null or f.user.userId = :memberId)
        order by f.createdAt desc, f.id desc
    """, countQuery = """
        select count(f)
        from Feed f
        join f.pack p
        where (:packId is null or p.id = :packId)
          and (:categoryId is null or p.category.id = :categoryId)
          and (:memberId is null or f.user.userId = :memberId)
    """)
    Page<Feed> search(@Param("packId") Long packId, @Param("categoryId") Long categoryId,
            @Param("memberId") Long memberId, Pageable pageable);

    @Modifying
    @Query("UPDATE Feed f SET f.likeCount = f.likeCount + 1 WHERE f.id = :feedId")
    void incrementLikeCount(@Param("feedId") Long id);

    @Modifying
    @Query("UPDATE Feed f SET f.likeCount = f.likeCount - 1 WHERE f.id = :feedId AND f.likeCount > 0")
    void decrementLikeCount(@Param("feedId") Long id);

    /** 그 회원이 좋아요를 누른 후기마다 세는 칸을 하나 줄인다. 좋아요 행을 지우기 전에 부른다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE Feed f
        SET f.likeCount = CASE WHEN f.likeCount > 0 THEN f.likeCount - 1 ELSE 0 END
        WHERE f.id IN (SELECT l.feed.id FROM FeedLike l WHERE l.member = :member)
    """)
    void decrementLikeCountOfLikedBy(@Param("member") Member member);

    List<Feed> findAllByUser(Member user);
}
