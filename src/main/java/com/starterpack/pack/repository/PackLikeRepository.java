package com.starterpack.pack.repository;

import org.springframework.data.jpa.repository.Modifying;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackLike;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface PackLikeRepository extends JpaRepository<PackLike, Long> {
    boolean existsByPackAndMember(Pack pack, Member member);
    int deleteByPackAndMember(Pack pack, Member member);

    @Query("SELECT pl.pack.id FROM PackLike pl WHERE pl.member = :member AND pl.pack.id IN :packIds")
    Set<Long> findPackIdsByMemberAndPackIds(@Param("member") Member member, @Param("packIds") List<Long> packIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PackLike l WHERE l.member = :member")
    void deleteAllByMember(@Param("member") Member member);
}
