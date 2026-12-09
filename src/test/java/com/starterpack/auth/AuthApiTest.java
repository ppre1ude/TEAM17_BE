package com.starterpack.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.support.ContractAssert;
import com.starterpack.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

class AuthApiTest extends IntegrationTest {

    private static final String PASSWORD = "password1234";

    @Autowired ObjectMapper json;
    @Autowired MemberRepository memberRepository;
    @Autowired JwtTokenUtil jwtTokenUtil;

    private ResultActions signup(Map<String, Object> body) throws Exception {
        return mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private ResultActions signup(String email, String nickname) throws Exception {
        return signup(Map.of("email", email, "password", PASSWORD, "nickname", nickname));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password))));
    }

    /** 응답의 Set-Cookie 가운데 그 이름의 쿠키 한 줄. */
    private static String setCookie(MockHttpServletResponse response, String name) {
        return response.getHeaders("Set-Cookie").stream()
                .filter(header -> header.startsWith(name + "="))
                .findFirst().orElseThrow(() -> new AssertionError("Set-Cookie 에 " + name + " 이 없다"));
    }

    private static Cookie cookieOf(MockHttpServletResponse response, String name) {
        return new Cookie(name, response.getCookie(name).getValue());
    }

    @Test
    void 이메일_비밀번호_닉네임으로_가입한다() throws Exception {
        ResultActions result = signup("new@example.com", "새회원")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").isNumber())
                .andExpect(jsonPath("$.email").value("new@example.com"))
                .andExpect(jsonPath("$.nickname").value("새회원"))
                .andExpect(jsonPath("$.profileImageUrl").value(""))
                .andExpect(jsonPath("$.provider").value("EMAIL"));

        ContractAssert.hasExactKeys(result, "$", "userId", "email", "nickname", "profileImageUrl", "provider", "bio");
    }

    @Test
    void 예전_칸을_보내도_무시하고_가입된다() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", "old@example.com");
        body.put("password", PASSWORD);
        body.put("nickname", "예전화면");
        body.put("name", "이름");
        body.put("birthDate", "2000-01-01");
        body.put("gender", "MALE");
        body.put("phoneNumber", "010-0000-0000");

        signup(body).andExpect(status().isCreated());
    }

    @Test
    void 닉네임_규칙이_틀리면_400() throws Exception {
        for (String nickname : new String[] {"a", "가".repeat(21), "탈퇴한 회원"}) {
            signup("rule@example.com", nickname)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isString());
        }
    }

    @Test
    void 이메일이나_비밀번호_규칙이_틀리면_400() throws Exception {
        signup(Map.of("email", "not-an-email", "password", PASSWORD, "nickname", "회원하나"))
                .andExpect(status().isBadRequest());
        signup(Map.of("email", "short@example.com", "password", "1234567", "nickname", "회원둘"))
                .andExpect(status().isBadRequest());
        signup(Map.of("email", "long@example.com", "password", "p".repeat(73), "nickname", "회원셋"))
                .andExpect(status().isBadRequest());
        signup(Map.of("email", "none@example.com", "password", PASSWORD))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 같은_이메일은_409() throws Exception {
        signup("same@example.com", "첫회원").andExpect(status().isCreated());

        signup("same@example.com", "둘째회원").andExpect(status().isConflict());
    }

    @Test
    void 같은_닉네임은_409() throws Exception {
        signup("one@example.com", "같은닉네임").andExpect(status().isCreated());

        signup("two@example.com", "같은닉네임").andExpect(status().isConflict());
    }

    @Test
    void 로그인하면_쿠키_둘이_Lax_HttpOnly로_온다() throws Exception {
        signup("login@example.com", "로그인회원").andExpect(status().isCreated());

        MockHttpServletResponse response = login("login@example.com", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(content().string(""))
                .andReturn().getResponse();

        // 테스트 설정은 app.cookie.secure: false 다.
        assertThat(setCookie(response, "jwt_token"))
                .contains("Max-Age=1800").contains("Path=/").contains("HttpOnly").contains("SameSite=Lax")
                .doesNotContain("Domain").doesNotContain("Secure");
        assertThat(setCookie(response, "refresh_token"))
                .contains("Max-Age=1209600").contains("Path=/").contains("HttpOnly").contains("SameSite=Lax")
                .doesNotContain("Domain").doesNotContain("Secure");
    }

    @Test
    void 비밀번호가_틀리면_401() throws Exception {
        signup("wrong@example.com", "틀린회원").andExpect(status().isCreated());

        login("wrong@example.com", "password9999")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void 없는_이메일과_비밀번호_없는_회원도_401() throws Exception {
        Member kakaoLike = fx.member("비번없음");

        login("nobody@example.com", PASSWORD).andExpect(status().isUnauthorized());
        login(kakaoLike.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void 비활성_회원은_로그인_401() throws Exception {
        signup("off@example.com", "비활성회원").andExpect(status().isCreated());
        memberRepository.findByEmail("off@example.com").orElseThrow().setIsActive(false);

        login("off@example.com", PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void 데모_로그인은_본문_없이_데모_회원으로_들어간다() throws Exception {
        fx.demo();

        MockHttpServletResponse response = mvc.perform(post("/api/auth/demo"))
                .andExpect(status().isOk())
                .andExpect(content().string(""))
                .andReturn().getResponse();
        assertThat(setCookie(response, "refresh_token")).contains("Max-Age=1209600");

        mvc.perform(get("/api/auth/me").cookie(cookieOf(response, "jwt_token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("데모 계정"))
                .andExpect(jsonPath("$.provider").value("DEMO"))
                .andExpect(jsonPath("$.email").value((Object) null));
    }

    @Test
    void 두_사람이_같은_데모_계정에_들어가도_둘_다_유지된다() throws Exception {
        fx.demo();
        MockHttpServletResponse first = mvc.perform(post("/api/auth/demo")).andReturn().getResponse();
        MockHttpServletResponse second = mvc.perform(post("/api/auth/demo")).andReturn().getResponse();

        mvc.perform(post("/api/auth/refresh").cookie(cookieOf(first, "refresh_token"))).andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").cookie(cookieOf(second, "refresh_token"))).andExpect(status().isOk());
    }

    @Test
    void me는_계약의_회원_칸만_준다() throws Exception {
        Member member = fx.member("회원");

        ResultActions result = mvc.perform(get("/api/auth/me").cookie(fx.loginCookie(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(member.getUserId()))
                .andExpect(jsonPath("$.nickname").value("회원"));

        ContractAssert.hasExactKeys(result, "$", "userId", "email", "nickname", "profileImageUrl", "provider", "bio");
    }

    @Test
    void me는_bio를_준다() throws Exception {
        Member member = fx.member("회원");

        mvc.perform(get("/api/auth/me").cookie(fx.loginCookie(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value(""));

        member.setBio("주말마다 달립니다");
        mvc.perform(get("/api/auth/me").cookie(fx.loginCookie(member)))
                .andExpect(jsonPath("$.bio").value("주말마다 달립니다"));
    }

    @Test
    void 가입_응답에_bio가_빈_글자로_있다() throws Exception {
        signup("bio@example.com", "소개없음")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bio").value(""));
    }

    @Test
    void me는_로그인_안_하면_401() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void 리프레시_토큰을_액세스_쿠키_자리에_넣으면_로그인이_아니다() throws Exception {
        Member member = fx.member("회원");
        Cookie forged = new Cookie("jwt_token", jwtTokenUtil.createRefreshToken(member.getUserId()));

        mvc.perform(get("/api/auth/me").cookie(forged)).andExpect(status().isUnauthorized());
    }

    @Test
    void refresh는_리프레시_쿠키로_새_액세스_쿠키를_준다() throws Exception {
        signup("again@example.com", "다시받기").andExpect(status().isCreated());
        MockHttpServletResponse loggedIn = login("again@example.com", PASSWORD).andReturn().getResponse();

        MockHttpServletResponse response = mvc.perform(
                        post("/api/auth/refresh").cookie(cookieOf(loggedIn, "refresh_token")))
                .andExpect(status().isOk())
                .andExpect(content().json("{}", true))
                .andReturn().getResponse();

        assertThat(setCookie(response, "jwt_token")).contains("Max-Age=1800");
        mvc.perform(get("/api/auth/me").cookie(cookieOf(response, "jwt_token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("again@example.com"));
    }

    @Test
    void refresh는_쿠키가_없거나_틀리면_401() throws Exception {
        Member member = fx.member("회원");

        mvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", "not-a-token")))
                .andExpect(status().isUnauthorized());
        // 액세스 토큰은 리프레시 자리에서 통하지 않는다.
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token",
                        jwtTokenUtil.createAccessToken(member.getUserId(), member.getRole()))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logout은_쿠키_둘을_지운다() throws Exception {
        Member member = fx.member("회원");

        MockHttpServletResponse response = mvc.perform(post("/api/auth/logout")
                        .cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertThat(setCookie(response, "jwt_token")).contains("Max-Age=0").contains("SameSite=Lax");
        assertThat(setCookie(response, "refresh_token")).contains("Max-Age=0").contains("SameSite=Lax");
    }

    @Test
    void logout은_로그인하지_않아도_200() throws Exception {
        mvc.perform(post("/api/auth/logout").cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isOk());
    }
}
