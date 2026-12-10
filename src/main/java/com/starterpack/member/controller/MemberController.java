package com.starterpack.member.controller;

import com.starterpack.member.dto.MemberProfileResponseDto;
import com.starterpack.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @GetMapping("/{userId}")
    @Operation(summary = "회원 한 명의 공개 정보", description = "로그인 없이 볼 수 있습니다. 탈퇴한 회원은 404입니다.")
    public MemberProfileResponseDto getProfile(@PathVariable Long userId) {
        return MemberProfileResponseDto.from(memberService.getProfile(userId));
    }
}
