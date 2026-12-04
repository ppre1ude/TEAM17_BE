package com.starterpack.auth.service;

import com.starterpack.auth.dto.KakaoUserInfoResponseDto;
import com.starterpack.auth.dto.LocalLoginRequestDto;
import com.starterpack.auth.dto.LocalSignUpRequestDto;
import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.auth.kakao.KakaoApiClient;
import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.member.dto.MemberCreationRequestDto;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Member.Provider;
import com.starterpack.member.entity.Role;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가입, 로그인, 탈퇴. 누구인지 확인해서 회원을 돌려준다. 쿠키는 컨트롤러가 AuthCookies 로 만든다.
 * 리프레시 토큰은 DB 에 저장하지 않고 서명·만료·회원 활성 여부로만 확인한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberService memberService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenUtil jwtTokenUtil;
    private final MemberRepository memberRepository;
    private final KakaoApiClient kakaoApiClient;

    @Transactional
    public Member localSignUp(LocalSignUpRequestDto requestDto) {
        return memberService.addMember(MemberCreationRequestDto.builder()
                .email(requestDto.email())
                .encodedPassword(passwordEncoder.encode(requestDto.password()))
                .nickname(requestDto.nickname())
                .provider(Provider.EMAIL)
                .build());
    }

    /** 이메일이 없거나, 비밀번호가 없는 회원이거나, 비활성이거나, 비밀번호가 틀리면 모두 같은 401 이다. */
    @Transactional(readOnly = true)
    public Member localLogin(LocalLoginRequestDto requestDto) {
        return memberRepository.findByEmail(requestDto.email())
                .filter(Member::getIsActive)
                .filter(member -> member.getPassword() != null
                        && passwordEncoder.matches(requestDto.password(), member.getPassword()))
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
    }

    /** 데모 계정은 비밀번호 없이 들어간다. */
    @Transactional(readOnly = true)
    public Member demoLogin() {
        return memberRepository.findFirstByProvider(Provider.DEMO)
                .filter(Member::getIsActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    /** 리프레시 토큰의 주인. 토큰이 없거나 틀리거나, 회원이 없거나 비활성이면 401 이다. */
    @Transactional(readOnly = true)
    public Member memberOfRefreshToken(String refreshToken) {
        if (refreshToken == null) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        return jwtTokenUtil.parseRefresh(refreshToken)
                .flatMap(memberRepository::findById)
                .filter(Member::getIsActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));
    }

    /**
     * 카카오 로그인. 처음이면 가입시킨다. 카카오와 통신하는 동안 DB 트랜잭션을 잡지 않는다.
     * 비활성 회원이면 로그인시키지 않는다.
     */
    public Member kakaoLogin(String code) {
        KakaoUserInfoResponseDto userInfo = kakaoApiClient.fetchUserInfo(kakaoApiClient.fetchAccessToken(code));

        Member member = memberService.findOrCreateKakaoMember(
                String.valueOf(userInfo.id()), userInfo.nickname(), userInfo.profileImageUrl());
        if (!member.getIsActive()) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        return member;
    }

    /**
     * 회원 탈퇴. 데모 계정과 운영 계정은 탈퇴할 수 없다(403).
     * 카카오 회원은 카카오 쪽 연결을 먼저 끊는다. 끊지 못해도 탈퇴는 계속한다.
     */
    public void withdraw(Member member) {
        if (member.getProvider() == Provider.DEMO || member.getRole() == Role.ADMIN) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }

        if (member.getProvider() == Provider.KAKAO && member.getProviderId() != null) {
            try {
                kakaoApiClient.unlink(member.getProviderId());
            } catch (RuntimeException e) {
                log.warn("카카오 연결 끊기 실패(탈퇴는 계속): {}", e.getMessage());
            }
        }
        memberService.withdraw(member.getUserId());
    }
}
