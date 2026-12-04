package com.starterpack.auth.controller;

import com.starterpack.auth.AuthCookies;
import com.starterpack.auth.dto.LocalLoginRequestDto;
import com.starterpack.auth.dto.LocalSignUpRequestDto;
import com.starterpack.auth.dto.MeResponseDto;
import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.auth.login.Login;
import com.starterpack.auth.service.AuthService;
import com.starterpack.member.entity.Member;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AuthCookies authCookies;
    private final JwtTokenUtil jwtTokenUtil;
    private final CsrfTokenRepository csrfTokenRepository;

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
        addCookie(response, authCookies.clearAccess());
        addCookie(response, authCookies.clearRefresh());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/me")
    @Operation(summary = "로그인한 회원 정보")
    @SecurityRequirement(name = "CookieAuthentication")
    public ResponseEntity<MeResponseDto> getCurrentMember(@Login Member member) {
        return ResponseEntity.ok(MeResponseDto.from(member));
    }

    @GetMapping("/kakao/callback")
    @Operation(summary = "[내부 API] 카카오 로그인 콜백", description = "카카오가 준 인가 코드로 로그인하거나 가입시킵니다.")
    public void kakaoCallback(@RequestParam String code, HttpServletResponse response) throws IOException {
        issueCookies(response, authService.kakaoLogin(code));
        response.sendRedirect("https://team-17-fe-theta.vercel.app");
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

    private static void addCookie(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
