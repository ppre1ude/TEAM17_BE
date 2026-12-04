package com.starterpack.pack.repository;

import java.util.List;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.PackComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PackCommentRepository extends JpaRepository<PackComment, Long> {

    @EntityGraph(attributePaths = {"author", "parent"})
    Page<PackComment> findByPackId(Long packId, Pageable pageable);

    @Modifying
    @Query("UPDATE PackComment c SET c.likeCount = c.likeCount + 1 WHERE c.id = :id")
    void incrementLikeCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE PackComment c SET c.likeCount = CASE WHEN c.likeCount > 0 THEN c.likeCount - 1 ELSE 0 END WHERE c.id = :id")
    void decrementLikeCount(@Param("id") Long id);

    /** 그 회원이 좋아요를 누른 댓글마다 세는 칸을 하나 줄인다. 좋아요 행을 지우기 전에 부른다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE PackComment c
        SET c.likeCount = CASE WHEN c.likeCount > 0 THEN c.likeCount - 1 ELSE 0 END
        WHERE c.id IN (SELECT l.comment.id FROM PackCommentLike l WHERE l.member = :member)
    """)
    void decrementLikeCountOfLikedBy(@Param("member") Member member);

    List<PackComment> findAllByAuthorAndDeletedFalse(Member author);
}
