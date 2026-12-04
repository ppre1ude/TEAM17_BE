package com.starterpack.auth.jwt;

import com.starterpack.auth.AuthCookies;
import com.starterpack.auth.CustomMemberDetails;
import com.starterpack.auth.service.MemberDetailsServiceImpl;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

/**
 * 요청의 쿠키로 누가 로그인했는지 정한다. 공개 주소에서도 돈다(로그인한 회원 기준으로 답하기 위해).
 * 사진 주소(/api/files/)만 건너뛴다.
 *
 * 1. jwt_token 이 유효하고 회원이 활성이면 그 회원이다.
 * 2. 아니고 refresh_token 이 유효하고 회원이 활성이면 그 회원이고, 새 jwt_token 쿠키를 붙인다.
 * 3. 쿠키가 하나라도 있었는데 1·2 가 아니면 로그아웃 상태로 넘기고 두 쿠키를 지운다.
 * 4. 쿠키가 없으면 아무것도 하지 않는다.
 */
@RequiredArgsConstructor
public class JwtTokenFilter extends OncePerRequestFilter {

    private final MemberDetailsServiceImpl memberDetailsService;
    private final JwtTokenUtil jwtTokenUtil;
    private final AuthCookies authCookies;

    /** 사진 주소는 누가 보든 같고 브라우저가 기억하는 응답이다. 회원을 찾지도, 쿠키를 붙이지도 않는다. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/api/files/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        Cookie access = WebUtils.getCookie(request, AuthCookies.ACCESS);
        Cookie refresh = WebUtils.getCookie(request, AuthCookies.REFRESH);

        Optional<CustomMemberDetails> member = activeMember(access, jwtTokenUtil::parseAccess);
        if (member.isEmpty()) {
            member = activeMember(refresh, jwtTokenUtil::parseRefresh);
            if (member.isPresent()) {
                Long memberId = member.get().getMember().getUserId();
                addCookie(response, authCookies.access(
                        jwtTokenUtil.createAccessToken(memberId, member.get().getMember().getRole())));
            } else if (access != null || refresh != null) {
                addCookie(response, authCookies.clearAccess());
                addCookie(response, authCookies.clearRefresh());
            }
        }

        member.ifPresent(details -> SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())));

        filterChain.doFilter(request, response);
    }

    /** 쿠키의 토큰이 유효하고 그 회원이 있고 활성일 때만 회원을 돌려준다. */
    private Optional<CustomMemberDetails> activeMember(Cookie cookie, Function<String, Optional<Long>> parser) {
        return Optional.ofNullable(cookie)
                .map(Cookie::getValue)
                .flatMap(parser)
                .flatMap(memberDetailsService::loadById)
                .filter(CustomMemberDetails::isEnabled);
    }

    private static void addCookie(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
