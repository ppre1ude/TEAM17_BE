package com.starterpack.pack.repository;

import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.PackComment;
import com.starterpack.pack.entity.PackCommentLike;
import java.util.Collection;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PackCommentLikeRepository extends JpaRepository<PackCommentLike, Long> {

    boolean existsByCommentAndMember(PackComment comment, Member member);

    int deleteByCommentAndMember(PackComment comment, Member member);

    @Query("SELECT l.comment.id FROM PackCommentLike l WHERE l.member = :member AND l.comment.id IN :commentIds")
    Set<Long> findCommentIdsByMemberAndCommentIds(@Param("member") Member member,
            @Param("commentIds") Collection<Long> commentIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PackCommentLike l WHERE l.member = :member")
    void deleteAllByMember(@Param("member") Member member);
}
