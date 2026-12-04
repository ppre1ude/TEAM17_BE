package com.starterpack.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 카카오 회원 정보에서 읽는 것: 회원 번호, 닉네임, 프로필 사진. 나머지는 받지 않는다. */
public record KakaoUserInfoResponseDto(
        Long id,
        @JsonProperty("kakao_account") KakaoAccount kakaoAccount
) {
    public record KakaoAccount(
            Profile profile
    ) {}

    public record Profile(
            String nickname,
            @JsonProperty("profile_image_url") String profileImageUrl
    ) {}

    /** 동의하지 않았으면 null 이다. */
    public String nickname() {
        return hasProfile() ? kakaoAccount.profile().nickname() : null;
    }

    /** 동의하지 않았으면 null 이다. */
    public String profileImageUrl() {
        return hasProfile() ? kakaoAccount.profile().profileImageUrl() : null;
    }

    private boolean hasProfile() {
        return kakaoAccount != null && kakaoAccount.profile() != null;
    }
}
