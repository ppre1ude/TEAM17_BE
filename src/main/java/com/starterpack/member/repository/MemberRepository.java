package com.starterpack.member.repository;

import com.starterpack.member.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {
    
    // 이메일로 멤버 조회
    Optional<Member> findByEmail(String email);
    
    // 이메일 존재 여부 확인
    boolean existsByEmail(String email);
    
    // 프로바이더와 프로바이더 ID로 멤버 조회 (소셜 로그인용)
    Optional<Member> findByProviderAndProviderId(Member.Provider provider, String providerId);
    
    // 그 가입 방법의 첫 회원 (데모 계정은 하나뿐이다)
    Optional<Member> findFirstByProvider(Member.Provider provider);

    // 닉네임 존재 여부 확인
    boolean existsByNickname(String nickname);

    // 나를 뺀 다른 회원이 그 닉네임을 쓰는지 (MySQL 은 대소문자를 가리지 않아, 나를 빼지 않으면 abc → ABC 가 겹친다)
    boolean existsByNicknameAndUserIdNot(String nickname, Long userId);

}
