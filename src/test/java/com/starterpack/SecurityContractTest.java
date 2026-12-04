package com.starterpack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class SecurityContractTest extends IntegrationTest {

    /** 프론트엔드가 하듯 XSRF-TOKEN 쿠키와 X-XSRF-TOKEN 헤더에 같은 값을 싣는다. */
    private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) {
        return request.cookie(new Cookie("XSRF-TOKEN", "test-csrf")).header("X-XSRF-TOKEN", "test-csrf");
    }

    @Test
    void 오류_본문에_message가_있다() throws Exception {
        mvc.perform(get("/api/starterPack/packs/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.errorMessage").doesNotExist());
    }

    @Test
    void 로그인이_필요한_API는_401과_message() throws Exception {
        mvc.perform(withCsrf(post("/api/starterPack/packs"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void CSRF_토큰이_없으면_403() throws Exception {
        Member member = fx.member("회원");
        Pack pack = fx.pack(member);

        mvc.perform(post("/api/starterPack/packs/{id}/like", pack.getId()).cookie(fx.loginCookie(member)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void 실제_CSRF_흐름이_통과한다() throws Exception {
        Member member = fx.member("회원");
        Pack pack = fx.pack(member);

        MockHttpServletResponse issued = mvc.perform(get("/api/auth/csrf-token"))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        String token = issued.getHeader("X-XSRF-TOKEN");
        assertThat(token).isNotBlank();
        assertThat(issued.getCookie("XSRF-TOKEN").getValue()).isEqualTo(token);

        mvc.perform(post("/api/starterPack/packs/{id}/like", pack.getId())
                        .cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", token))
                        .header("X-XSRF-TOKEN", token))
                .andExpect(status().isOk());
    }

    @Test
    void 없는_주소는_404() throws Exception {
        mvc.perform(get("/api/nope").cookie(fx.loginCookie(fx.member("회원"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void 지원하지_않는_메서드는_405() throws Exception {
        mvc.perform(withCsrf(put("/api/starterPack/packs")).cookie(fx.loginCookie(fx.member("회원"))))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void 읽을_수_없는_본문은_400() throws Exception {
        mvc.perform(withCsrf(post("/api/starterPack/packs")).cookie(fx.loginCookie(fx.member("회원")))
                        .contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void 공개_GET은_로그인_없이_200() throws Exception {
        Member member = fx.member("회원");
        Pack pack = fx.pack(member);

        mvc.perform(get("/api/starterPack/packs")).andExpect(status().isOk());
        mvc.perform(get("/api/starterPack/packs/{id}", pack.getId())).andExpect(status().isOk());
        mvc.perform(get("/api/starterPack/categories/{id}/packs", pack.getCategory().getId()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/starterPack/{packId}/comments", pack.getId())).andExpect(status().isOk());
        mvc.perform(get("/api/feeds")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void 로그인한_회원은_로그아웃할_수_있다() throws Exception {
        mvc.perform(withCsrf(post("/api/auth/logout")).cookie(fx.loginCookie(fx.member("회원"))))
                .andExpect(status().isOk());
    }

    @Test
    void 로그인_전용_GET은_로그인_없이_401() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void XSRF_쿠키는_Lax이고_Domain이_없다() throws Exception {
        String setCookie = mvc.perform(get("/api/auth/csrf-token"))
                .andReturn().getResponse().getHeader("Set-Cookie");

        assertThat(setCookie).startsWith("XSRF-TOKEN=").contains("SameSite=Lax")
                .doesNotContain("Domain").doesNotContain("HttpOnly")
                // 테스트 설정은 app.cookie.secure: false 다.
                .doesNotContain("Secure");
    }

    @Test
    void CORS_헤더를_주지_않는다() throws Exception {
        mvc.perform(get("/api/starterPack/packs").header("Origin", "https://evil.example.com"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void API_응답은_캐시하지_않는다() throws Exception {
        mvc.perform(get("/api/starterPack/packs"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }
}
