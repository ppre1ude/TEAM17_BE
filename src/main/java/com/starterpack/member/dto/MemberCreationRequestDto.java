package com.starterpack.member.dto;

import com.starterpack.member.entity.Member;
import lombok.Builder;

/** 이메일 가입으로 회원을 만들 때 쓰는 내부 DTO. */
@Builder
public record MemberCreationRequestDto(
        String email,
        String encodedPassword,
        String nickname,
        Member.Provider provider,
        String providerId
) {
}
