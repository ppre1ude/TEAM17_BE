package com.starterpack.member.service;

import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.member.dto.MemberCreationRequestDto;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Member.Provider;
import com.starterpack.member.entity.Role;
import com.starterpack.member.repository.MemberRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberRepository memberRepository;
    private final NicknameService nicknameService;

    public List<Member> findAllMembers() {
        return memberRepository.findAll();
    }

    @Transactional
    public Member addMember(MemberCreationRequestDto request) {
        if (request.email() != null && memberRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.MEMBER_EMAIL_DUPLICATED);
        }

        if (memberRepository.existsByNickname(request.nickname())) {
            throw new BusinessException(ErrorCode.MEMBER_NICKNAME_DUPLICATED);
        }

        return memberRepository.save(Member.createUser(request.email(), request.encodedPassword(),
                request.nickname(), request.provider(), request.providerId()));
    }

    /**
     * 카카오 회원 번호로 회원을 찾고, 처음이면 가입시킨다. 이메일은 받지 않는다(NULL).
     * 닉네임이 이미 쓰이고 있으면 뒤에 숫자를 붙인다.
     */
    @Transactional
    public Member findOrCreateKakaoMember(String kakaoId, String nickname, String profileImageUrl) {
        return memberRepository.findByProviderAndProviderId(Provider.KAKAO, kakaoId).orElseGet(() -> {
            Member member = Member.createUser(null, null, nicknameService.uniqueFrom(nickname),
                    Provider.KAKAO, kakaoId);
            // 칸 길이(500)를 넘는 주소는 버린다.
            if (profileImageUrl != null && profileImageUrl.length() <= 500) {
                member.setProfileImageUrl(profileImageUrl);
            }
            return memberRepository.save(member);
        });
    }

    /** 남에게 보여 줄 회원. 탈퇴한 회원은 없는 회원과 같다. 관리자가 꺼 둔 회원은 보인다. */
    public Member getProfile(Long userId) {
        return memberRepository.findById(userId)
                .filter(member -> !member.isWithdrawn())
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    @Transactional
    public void withdraw(Long userId) {
        memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND))
                .withdraw();
    }

    /**
     * 활성 여부를 뒤집고 바뀐 값을 돌려준다. 탈퇴한 회원은 되살리지 않고,
     * 운영 계정은 끄지 않는다(끄면 관리자 화면에 다시 들어올 수 없다).
     */
    @Transactional
    public boolean toggleActive(Long userId) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.isWithdrawn() || member.getRole() == Role.ADMIN) {
            return member.getIsActive();
        }

        member.setIsActive(!member.getIsActive());
        return member.getIsActive();
    }
}
