package com.starterpack.member.dto;

import com.starterpack.member.entity.Member;

/** 누구나 볼 수 있는 회원 정보. 이메일과 가입 방법은 넣지 않는다. 사진과 소개는 없으면 "" 이다. */
public record MemberProfileResponseDto(
        Long userId,
        String nickname,
        String profileImageUrl,
        String bio
) {
    public static MemberProfileResponseDto from(Member member) {
        return new MemberProfileResponseDto(
                member.getUserId(),
                member.getNickname(),
                member.getProfileImageUrl() == null ? "" : member.getProfileImageUrl(),
                member.getBio() == null ? "" : member.getBio());
    }
}
