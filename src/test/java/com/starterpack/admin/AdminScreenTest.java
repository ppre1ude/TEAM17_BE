package com.starterpack.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.starterpack.feed.entity.Feed;
import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.pack.entity.Pack;
import com.starterpack.support.IntegrationTest;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class AdminScreenTest extends IntegrationTest {

    @Autowired MemberRepository memberRepository;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping;

    @Test
    void 남는_관리자_주소만_등록되어_있다() {
        Set<String> adminMappings = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPatternValues().stream()
                        .filter(pattern -> pattern.startsWith("/admin"))
                        .flatMap(pattern -> info.getMethodsCondition().getMethods().stream()
                                .map(method -> method + " " + pattern)))
                .collect(Collectors.toSet());

        assertThat(adminMappings).containsExactlyInAnyOrder(
                "GET /admin", "GET /admin/login", "POST /admin/login",
                "GET /admin/packs", "POST /admin/packs/{id}/delete",
                "GET /admin/feeds", "POST /admin/feeds/{id}/delete",
                "GET /admin/members", "POST /admin/members/{userId}/toggle-active",
                "GET /admin/categories");
    }

    @Test
    void 관리자_목록_화면이_열린다() throws Exception {
        Member admin = fx.admin();
        Member writer = fx.member("글쓴이");
        fx.review(writer, fx.pack(writer));

        for (String url : new String[] {"/admin", "/admin/packs", "/admin/feeds", "/admin/members", "/admin/categories"}) {
            mvc.perform(get(url).cookie(fx.loginCookie(admin))).andExpect(status().isOk());
        }
    }

    @Test
    void 팩을_내리면_API_목록에서_빠진다() throws Exception {
        Member admin = fx.admin();
        Pack pack = fx.pack(fx.member("글쓴이"));

        mvc.perform(post("/admin/packs/{id}/delete", pack.getId()).cookie(fx.loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/api/starterPack/packs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packs[*].id", not(hasItem(pack.getId().intValue()))));
    }

    @Test
    void 후기를_내리면_API_목록에서_빠진다() throws Exception {
        Member admin = fx.admin();
        Member writer = fx.member("글쓴이");
        Feed review = fx.review(writer, fx.pack(writer));

        mvc.perform(post("/admin/feeds/{id}/delete", review.getId()).cookie(fx.loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/api/feeds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].feedId", not(hasItem(review.getId().intValue()))));
    }

    @Test
    void 회원_활성을_끄고_다시_켠다() throws Exception {
        Member admin = fx.admin();
        Member target = fx.member("대상");

        mvc.perform(post("/admin/members/{userId}/toggle-active", target.getUserId())
                        .cookie(fx.loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(memberRepository.findById(target.getUserId()).orElseThrow().getIsActive()).isFalse();

        mvc.perform(post("/admin/members/{userId}/toggle-active", target.getUserId())
                        .cookie(fx.loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(memberRepository.findById(target.getUserId()).orElseThrow().getIsActive()).isTrue();
    }

    @Test
    void 일반_회원은_관리자_화면에_못_들어간다() throws Exception {
        mvc.perform(get("/admin/packs").cookie(fx.loginCookie(fx.member("일반"))))
                .andExpect(status().isForbidden());
    }
}
