package com.starterpack.auth.dto;

import com.starterpack.member.entity.Member;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 이메일 가입 요청. 이메일, 비밀번호, 닉네임만 받는다. */
public record LocalSignUpRequestDto(
        @NotBlank(message = "이메일은 필수입니다")
        @Email(message = "올바른 이메일 형식이 아닙니다")
        @Size(max = 100, message = "이메일은 100자를 초과할 수 없습니다")
        String email,

        // BCrypt 는 72바이트까지만 본다.
        @NotBlank(message = "비밀번호는 필수입니다")
        @Size(min = 8, max = 72, message = "비밀번호는 8자 이상 72자 이하여야 합니다")
        String password,

        @NotNull(message = "닉네임은 필수입니다")
        @Pattern(regexp = Member.NICKNAME_RULE, message = Member.NICKNAME_MESSAGE)
        String nickname
) {}
