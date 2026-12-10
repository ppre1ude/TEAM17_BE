package com.starterpack.auth.controller;

import com.starterpack.auth.AuthCookies;
import com.starterpack.auth.SafeRedirect;
import com.starterpack.auth.dto.LocalLoginRequestDto;
import com.starterpack.auth.dto.LocalSignUpRequestDto;
import com.starterpack.auth.dto.MeResponseDto;
import com.starterpack.auth.dto.ProfileUpdateRequestDto;
import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.auth.login.Login;
import com.starterpack.auth.service.AuthService;
import com.starterpack.member.entity.Member;
import com.starterpack.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final MemberService memberService;
    private final AuthCookies authCookies;
    private final JwtTokenUtil jwtTokenUtil;
    private final CsrfTokenRepository csrfTokenRepository;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @PostMapping("/signup")
    @Operation(summary = "이메일 가입", description = "이메일, 비밀번호, 닉네임으로 가입합니다.")
    public ResponseEntity<MeResponseDto> localSignUp(@Valid @RequestBody LocalSignUpRequestDto requestDto) {
        Member member = authService.localSignUp(requestDto);
        return ResponseEntity.status(HttpStatus.CREATED).body(MeResponseDto.from(member));
    }

    @PostMapping("/login")
    @Operation(summary = "이메일 로그인", description = "확인되면 액세스·리프레시 토큰을 HttpOnly 쿠키로 줍니다.")
    public ResponseEntity<Void> localLogin(
            @Valid @RequestBody LocalLoginRequestDto requestDto,
            HttpServletResponse response
    ) {
        issueCookies(response, authService.localLogin(requestDto));
        return ResponseEntity.ok().build();
    }

    @PostMapping("/demo")
    @Operation(summary = "데모 로그인", description = "데모 계정으로 로그인합니다. 요청 본문이 없습니다.")
    public ResponseEntity<Void> demoLogin(HttpServletResponse response) {
        issueCookies(response, authService.demoLogin());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/refresh")
    @Operation(summary = "액세스 토큰 다시 받기", description = "리프레시 토큰 쿠키로 새 액세스 토큰 쿠키를 받습니다.")
    public ResponseEntity<Map<String, Object>> reissueAccessToken(
            @CookieValue(name = AuthCookies.REFRESH, required = false) String refreshToken,
            HttpServletResponse response
    ) {
        Member member = authService.memberOfRefreshToken(refreshToken);
        addCookie(response, authCookies.access(jwtTokenUtil.createAccessToken(member.getUserId(), member.getRole())));
        return ResponseEntity.ok(Map.of());
    }

    @PostMapping("/logout")
    @Operation(summary = "로그아웃", description = "토큰 쿠키 둘을 지웁니다. 로그인하지 않았어도 됩니다.")
    public ResponseEntity<Void> logout(HttpServletResponse response) {
        clearCookies(response);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/me")
    @Operation(summary = "회원 탈퇴", description = "회원을 비활성으로 두고 이메일·비밀번호·프로필 사진을 지웁니다. 올린 글은 남습니다.")
    @SecurityRequirement(name = "CookieAuthentication")
    public ResponseEntity<Void> withdraw(@Login Member member, HttpServletResponse response) {
        authService.withdraw(member);
        clearCookies(response);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/me")
    @Operation(summary = "내 정보 고치기", description = "닉네임, 한 줄 소개, 프로필 사진을 고칩니다. 셋 다 보냅니다.")
    @SecurityRequirement(name = "CookieAuthentication")
    public ResponseEntity<MeResponseDto> updateProfile(@Login Member member,
            @Valid @RequestBody ProfileUpdateRequestDto request) {
        return ResponseEntity.ok(MeResponseDto.from(memberService.updateProfile(
                member.getUserId(), request.nickname(), request.bio(), request.profileImageUrl())));
    }

    @GetMapping("/me")
    @Operation(summary = "로그인한 회원 정보")
    @SecurityRequirement(name = "CookieAuthentication")
    public ResponseEntity<MeResponseDto> getCurrentMember(@Login Member member) {
        return ResponseEntity.ok(MeResponseDto.from(member));
    }

    /**
     * 카카오가 브라우저를 돌려보내는 주소. 화면이 아니라 브라우저 이동이므로 언제나 화면으로 돌려보낸다.
     * 성공하면 쿠키 둘과 함께 state 의 경로로, 사용자가 취소했거나 실패하면 쿠키 없이 로그인 화면으로 보낸다.
     *
     * <p>state 는 "확인 값:돌아갈 경로"다. 확인 값이 이 브라우저의 kakao_state 쿠키와 같아야 한다.
     * 남이 자기 카카오 계정의 인가 코드를 담은 링크를 보내 그 계정으로 로그인시키는 것을 막는다.
     */
    @GetMapping("/kakao/callback")
    @Operation(summary = "[내부 API] 카카오 로그인 콜백", description = "카카오가 준 인가 코드로 로그인하거나 가입시킵니다.")
    public void kakaoCallback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @CookieValue(name = AuthCookies.KAKAO_STATE, required = false) String expectedNonce,
            HttpServletResponse response
    ) throws IOException {
        if (expectedNonce != null) {
            addCookie(response, authCookies.clearKakaoState());
        }
        if (code == null) {
            response.sendRedirect(frontend("/login"));
            return;
        }
        String returnPath = returnPathOf(state, expectedNonce);
        if (returnPath == null) {
            log.warn("카카오 로그인 거절: state 의 확인 값이 kakao_state 쿠키와 맞지 않음");
            response.sendRedirect(frontend("/login"));
            return;
        }

        Member member;
        try {
            member = authService.kakaoLogin(code);
        } catch (RuntimeException e) {
            log.warn("카카오 로그인 실패: {}", e.getMessage());
            response.sendRedirect(frontend("/login"));
            return;
        }

        issueCookies(response, member);
        response.sendRedirect(frontend(SafeRedirect.path(returnPath)));
    }

    /** state 가 "확인 값:경로"이고 확인 값이 쿠키와 같으면 경로, 아니면 null. */
    private static String returnPathOf(String state, String expectedNonce) {
        if (state == null || expectedNonce == null || expectedNonce.isEmpty()) {
            return null;
        }
        String prefix = expectedNonce + ":";
        return state.startsWith(prefix) ? state.substring(prefix.length()) : null;
    }

    private String frontend(String path) {
        return frontendUrl.replaceAll("/+$", "") + path;
    }

    @GetMapping("/csrf-token")
    @Operation(summary = "CSRF 토큰 발급", description = "CSRF 토큰을 쿠키로 줍니다.")
    public ResponseEntity<Map<String, String>> getCsrfToken(
            HttpServletRequest request,
            HttpServletResponse response) {

        CsrfToken csrfToken = csrfTokenRepository.loadToken(request);

        if (csrfToken == null) {
            csrfToken = csrfTokenRepository.generateToken(request);
            csrfTokenRepository.saveToken(csrfToken, request, response);
        } else {
            response.setHeader(csrfToken.getHeaderName(), csrfToken.getToken());
        }

        return ResponseEntity.ok(Map.of(
                "token", csrfToken.getToken(),
                "headerName", csrfToken.getHeaderName()
        ));
    }

    private void issueCookies(HttpServletResponse response, Member member) {
        addCookie(response, authCookies.access(jwtTokenUtil.createAccessToken(member.getUserId(), member.getRole())));
        addCookie(response, authCookies.refresh(jwtTokenUtil.createRefreshToken(member.getUserId())));
    }

    private void clearCookies(HttpServletResponse response) {
        addCookie(response, authCookies.clearAccess());
        addCookie(response, authCookies.clearRefresh());
    }

    private static void addCookie(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
