package com.starterpack.auth.dto;

import com.starterpack.member.entity.Member;

/** 회원 정보 응답(가입, GET /api/auth/me). 프로필 사진이 없으면 "" 이다. */
public record MeResponseDto(
        Long userId,
        String email,
        String nickname,
        String profileImageUrl,
        String provider
) {
    public static MeResponseDto from(Member member) {
        return new MeResponseDto(
                member.getUserId(),
                member.getEmail(),
                member.getNickname(),
                member.getProfileImageUrl() == null ? "" : member.getProfileImageUrl(),
                member.getProvider().name());
    }
}
