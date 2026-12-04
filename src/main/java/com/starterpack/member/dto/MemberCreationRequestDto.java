package com.starterpack.member.dto;

import com.starterpack.auth.dto.KakaoUserInfoResponseDto;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Member.Provider;
import lombok.Builder;

/** 회원을 만들 때 쓰는 내부 DTO. 닉네임이 없으면 임의 닉네임을 붙인다. */
@Builder
public record MemberCreationRequestDto(
        String email,
        String encodedPassword,
        String nickname,
        Member.Provider provider,
        String providerId
) {
    public static MemberCreationRequestDto fromKakao(KakaoUserInfoResponseDto userInfo) {
        return MemberCreationRequestDto.builder()
                .email(userInfo.kakaoAccount().email())
                .provider(Provider.KAKAO)
                .providerId(userInfo.id().toString())
                .build();
    }
}
