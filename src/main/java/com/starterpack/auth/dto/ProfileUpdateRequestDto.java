package com.starterpack.auth.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 내 정보 고치기(PATCH /api/auth/me). 셋 다 보낸다. 값의 규칙은 MemberService.updateProfile 이 본다.
 * 닉네임은 바뀔 때만 규칙을 보므로 여기에 @Pattern 을 두지 않는다(데모 계정의 닉네임에는 빈칸이 있다).
 */
public record ProfileUpdateRequestDto(
        @NotNull(message = "닉네임은 필수입니다") String nickname,
        @NotNull(message = "소개는 필수입니다") String bio,
        @NotNull(message = "사진 주소는 필수입니다") String profileImageUrl
) {}
