package com.starterpack.auth;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 로그인 쿠키 둘(jwt_token, refresh_token)을 만드는 한 곳.
 * HttpOnly, SameSite=Lax, Path=/ 이고 Domain 은 주지 않는다. 화면과 API 가 같은 주소를 쓴다.
 */
@Component
public class AuthCookies {

    public static final String ACCESS = "jwt_token";
    public static final String REFRESH = "refresh_token";
    /** 화면이 카카오로 보내기 전에 넣는 확인 값. 콜백이 state 와 맞춰 보고 지운다. */
    public static final String KAKAO_STATE = "kakao_state";

    private final boolean secure;
    private final Duration accessMaxAge;
    private final Duration refreshMaxAge;

    public AuthCookies(
            @Value("${app.cookie.secure}") boolean secure,
            @Value("${jwt.access-expiration-ms}") long accessExpirationMs,
            @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs
    ) {
        this.secure = secure;
        this.accessMaxAge = Duration.ofMillis(accessExpirationMs);
        this.refreshMaxAge = Duration.ofMillis(refreshExpirationMs);
    }

    public ResponseCookie access(String token) {
        return cookie(ACCESS, token, accessMaxAge);
    }

    public ResponseCookie refresh(String token) {
        return cookie(REFRESH, token, refreshMaxAge);
    }

    public ResponseCookie clearAccess() {
        return cookie(ACCESS, "", Duration.ZERO);
    }

    public ResponseCookie clearRefresh() {
        return cookie(REFRESH, "", Duration.ZERO);
    }

    public ResponseCookie clearKakaoState() {
        return cookie(KAKAO_STATE, "", Duration.ZERO);
    }

    private ResponseCookie cookie(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}
