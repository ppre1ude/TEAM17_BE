package com.starterpack.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 액세스 토큰이 없거나 만료됐어도 리프레시 쿠키가 있으면 요청이 그대로 통한다. */
class SilentRefreshTest extends IntegrationTest {

    @Autowired JwtTokenUtil jwtTokenUtil;

    private Cookie refreshCookie(Member member) {
        return new Cookie("refresh_token", jwtTokenUtil.createRefreshToken(member.getUserId()));
    }

    private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request, Cookie... cookies) {
        Cookie[] all = new Cookie[cookies.length + 1];
        System.arraycopy(cookies, 0, all, 0, cookies.length);
        all[cookies.length] = new Cookie("XSRF-TOKEN", "t");
        return request.cookie(all).header("X-XSRF-TOKEN", "t");
    }

    private static List<String> setCookies(MockHttpServletResponse response) {
        return response.getHeaders("Set-Cookie");
    }

    private static void assertBothCleared(MockHttpServletResponse response) {
        assertThat(setCookies(response)).anySatisfy(c -> assertThat(c).startsWith("jwt_token=;").contains("Max-Age=0"));
        assertThat(setCookies(response))
                .anySatisfy(c -> assertThat(c).startsWith("refresh_token=;").contains("Max-Age=0"));
    }

    /** 회원이 저장한 팩. */
    private Pack bookmarkedBy(Member member) throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        mvc.perform(withCsrf(post("/api/starterPack/packs/{id}/bookmark", pack.getId()), fx.loginCookie(member)))
                .andExpect(status().isOk());
        return pack;
    }

    private static String bookmarkedPath(Pack pack) {
        // 저장 여부 칸이 팩 바로 아래든 한 단계 안이든 찾는다.
        return "$.packs[?(@.id == " + pack.getId() + ")]..isBookmarked";
    }

    @Test
    void 공개_GET도_로그인한_회원_기준으로_답한다() throws Exception {
        Member member = fx.member("회원");
        Pack pack = bookmarkedBy(member);

        mvc.perform(get("/api/starterPack/packs").cookie(fx.loginCookie(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath(bookmarkedPath(pack)).value(true));
        mvc.perform(get("/api/starterPack/packs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(bookmarkedPath(pack)).value(false));
    }

    @Test
    void 액세스_쿠키_없이_리프레시만_있으면_새_액세스_쿠키가_온다() throws Exception {
        Member member = fx.member("회원");
        Pack pack = bookmarkedBy(member);

        MockHttpServletResponse response = mvc.perform(get("/api/starterPack/packs").cookie(refreshCookie(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath(bookmarkedPath(pack)).value(true))
                .andReturn().getResponse();

        assertThat(setCookies(response)).singleElement().asString()
                .startsWith("jwt_token=").contains("Max-Age=1800").contains("HttpOnly").contains("SameSite=Lax");
        assertThat(jwtTokenUtil.parseAccess(response.getCookie("jwt_token").getValue())).contains(member.getUserId());
    }

    @Test
    void 만료된_액세스_쿠키와_리프레시가_있으면_새_액세스_쿠키가_온다() throws Exception {
        Member member = fx.member("회원");
        Cookie stale = new Cookie("jwt_token", "expired-or-broken");

        MockHttpServletResponse response = mvc.perform(get("/api/auth/me").cookie(stale, refreshCookie(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(member.getUserId()))
                .andReturn().getResponse();

        assertThat(setCookies(response)).singleElement().asString().startsWith("jwt_token=").contains("Max-Age=1800");
    }

    @Test
    void 리프레시만으로_로그인이_필요한_API도_통과한다() throws Exception {
        Member member = fx.member("회원");
        Pack pack = fx.pack(fx.member("글쓴이"));

        mvc.perform(withCsrf(post("/api/starterPack/packs/{id}/like", pack.getId()), refreshCookie(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isLiked").value(true));
    }

    @Test
    void 리프레시가_위조면_쿠키_둘을_지우고_공개는_200_보호는_401() throws Exception {
        Cookie forged = new Cookie("refresh_token", "forged");

        MockHttpServletResponse open = mvc.perform(get("/api/starterPack/packs").cookie(forged))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        MockHttpServletResponse guarded = mvc.perform(get("/api/auth/me").cookie(forged))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse();

        assertBothCleared(open);
        assertBothCleared(guarded);
    }

    @Test
    void 비활성_회원의_유효한_액세스_토큰은_로그아웃_상태다() throws Exception {
        Member member = fx.member("회원");
        member.setIsActive(false);

        MockHttpServletResponse response = mvc.perform(
                        get("/api/auth/me").cookie(fx.loginCookie(member), refreshCookie(member)))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse();

        assertBothCleared(response);
    }

    @Test
    void 지워진_회원의_토큰은_로그아웃_상태이고_공개는_200() throws Exception {
        Cookie access = new Cookie("jwt_token",
                jwtTokenUtil.createAccessToken(999_999_999L, com.starterpack.member.entity.Role.USER));

        MockHttpServletResponse response = mvc.perform(get("/api/starterPack/packs").cookie(access))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertBothCleared(response);
    }

    @Test
    void 유효한_액세스_쿠키가_있으면_Set_Cookie를_붙이지_않는다() throws Exception {
        Member member = fx.member("회원");

        MockHttpServletResponse response = mvc.perform(
                        get("/api/auth/me").cookie(fx.loginCookie(member), refreshCookie(member)))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertThat(setCookies(response)).isEmpty();
    }

    @Test
    void 쿠키가_없으면_Set_Cookie를_붙이지_않는다() throws Exception {
        MockHttpServletResponse response = mvc.perform(get("/api/starterPack/packs"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertThat(setCookies(response)).isEmpty();
    }

    @Test
    void 관리자_화면도_리프레시만으로_열린다() throws Exception {
        mvc.perform(get("/admin/packs").cookie(refreshCookie(fx.admin()))).andExpect(status().isOk());
    }

    @Test
    void Authorization_헤더의_토큰은_로그인으로_치지_않는다() throws Exception {
        Member member = fx.member("회원");
        String token = jwtTokenUtil.createAccessToken(member.getUserId(), member.getRole());

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
