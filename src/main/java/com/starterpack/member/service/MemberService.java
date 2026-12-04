package com.starterpack.member.service;

import com.starterpack.member.dto.MemberCreationRequestDto;
import com.starterpack.member.dto.MemberResponseDto;
import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberRepository memberRepository;
    private final NicknameService nicknameService;

    // 모든 멤버 조회
    public List<Member> findAllMembers() {
        return memberRepository.findAll();
    }

    // ID로 멤버 조회
    public MemberResponseDto findMemberById(Long userId) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        return new MemberResponseDto(member);
    }

    // 이메일로 멤버 조회 (내부용)
    public Optional<Member> findByEmail(String email) {
        return memberRepository.findByEmail(email);
    }

    @Transactional
    public MemberResponseDto addMember(MemberCreationRequestDto request) {
        // 이메일 중복 확인
        if (memberRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.MEMBER_EMAIL_DUPLICATED);
        }

        // 랜덤 닉네임 생성
        String randomNickname = nicknameService.generateUniqueNickname();

        // 일반 사용자 생성
        Member member = Member.createUser(
                request.email(),
                request.encodedPassword(),
                request.name(),
                randomNickname,
                request.provider(),
                request.providerId(),
                request.birthDate(),
                request.gender(),
                request.phoneNumber()
        );

        return new MemberResponseDto(memberRepository.save(member));
    }

    // 멤버 삭제 (소프트 삭제)
    @Transactional
    public void deleteMember(Long userId) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        
        member.setIsActive(false);
        memberRepository.save(member);
    }

    // 멤버 활성화 상태 변경
    @Transactional
    public MemberResponseDto updateMemberActiveStatus(Long userId, Boolean isActive) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        
        member.setIsActive(isActive);
        Member updatedMember = memberRepository.save(member);
        return new MemberResponseDto(updatedMember);
    }

    // 리프레쉬 토큰 업데이트
    @Transactional
    public void updateRefreshToken(Long memberId, String refreshToken) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        member.updateRefreshToken(refreshToken);
    }
}
