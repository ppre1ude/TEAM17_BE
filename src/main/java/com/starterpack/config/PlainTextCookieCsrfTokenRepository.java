package com.starterpack.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Setter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.util.StringUtils;

import java.util.UUID;

@Setter
public class PlainTextCookieCsrfTokenRepository implements CsrfTokenRepository {

    private static final String DEFAULT_COOKIE_NAME = "XSRF-TOKEN";
    private static final String DEFAULT_HEADER_NAME = "X-XSRF-TOKEN";
    private static final String DEFAULT_PARAMETER_NAME = "_csrf";

    private String cookieName = DEFAULT_COOKIE_NAME;
    private String headerName = DEFAULT_HEADER_NAME;
    private String parameterName = DEFAULT_PARAMETER_NAME;
    private boolean secure = true;
    private String cookiePath = "/";
    private String sameSite = "Lax";

    @Override
    public CsrfToken generateToken(HttpServletRequest request) {
        return new DefaultCsrfToken(this.headerName, this.parameterName,
                createNewToken());
    }

    @Override
    public void saveToken(CsrfToken token, HttpServletRequest request,
            HttpServletResponse response) {

        if (token == null) {
            return;
        }

        String tokenValue = token.getToken();

        // 화면의 스크립트가 읽어 헤더에 실어야 하므로 HttpOnly 가 아니다. Domain 은 주지 않는다.
        ResponseCookie cookie = ResponseCookie.from(this.cookieName, tokenValue)
                .path(this.cookiePath)
                .secure(this.secure)
                .httpOnly(false)
                .sameSite(this.sameSite)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        response.setHeader(this.headerName, tokenValue);

    }

    @Override
    public CsrfToken loadToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (this.cookieName.equals(cookie.getName())) {
                    String token = cookie.getValue();
                    if (StringUtils.hasText(token)) {
                        return new DefaultCsrfToken(this.headerName,
                                this.parameterName, token);
                    }
                }
            }
        }
        return null;
    }

    private String createNewToken() {
        return UUID.randomUUID().toString();
    }
}
