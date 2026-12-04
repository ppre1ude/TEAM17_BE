package com.starterpack.feed.repository;

import com.starterpack.feed.entity.Feed;
import com.starterpack.feed.entity.FeedLike;
import com.starterpack.member.entity.Member;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FeedLikeRepository extends JpaRepository<FeedLike, Long> {
    boolean existsByFeedAndMember(Feed feed, Member member);
    int deleteByFeedAndMember(Feed feed, Member member);

    @Query("SELECT fl.feed.id FROM FeedLike fl WHERE fl.member = :member AND fl.feed.id IN :feedIds")
    Set<Long> findFeedIdsByMemberAndFeedIds(@Param("member")Member member, @Param("feedIds") List<Long> feedIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM FeedLike fl WHERE fl.member = :member")
    void deleteAllByMember(@Param("member") Member member);
}
