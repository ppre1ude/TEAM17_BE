package com.starterpack.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.category.entity.Category;
import com.starterpack.category.repository.CategoryRepository;
import com.starterpack.feed.entity.Feed;
import com.starterpack.feed.repository.FeedRepository;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Role;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.repository.PackRepository;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminScreenTest {

    @Autowired MockMvc mvc;
    @Autowired JwtTokenUtil jwtTokenUtil;
    @Autowired MemberRepository memberRepository;
    @Autowired CategoryRepository categoryRepository;
    @Autowired PackRepository packRepository;
    @Autowired FeedRepository feedRepository;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping;

    private int seq = 0;

    private Member member(Role role) {
        int n = ++seq;
        Member m = new Member("admin-screen-" + n + "@example.com", null, "이름" + n, "관리자화면" + n,
                Member.Provider.EMAIL, null, null, null, null);
        m.setRole(role);
        return memberRepository.save(m);
    }

    private Cookie loginCookie(Member m) {
        return new Cookie("jwt_token", jwtTokenUtil.createAccessToken(m.getEmail(), m.getRole()));
    }

    private Category category() {
        Category c = new Category();
        c.setName("캠핑");
        return categoryRepository.save(c);
    }

    private Pack pack(Member owner) {
        return packRepository.save(Pack.builder().category(category()).member(owner).name("캠핑 팩").build());
    }

    private Feed review(Member author) {
        return feedRepository.save(Feed.builder().user(author).description("후기").imageUrl("review.jpg")
                .category(category()).build());
    }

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
        Member admin = member(Role.ADMIN);
        Member writer = member(Role.USER);
        pack(writer);
        review(writer);

        for (String url : new String[] {"/admin", "/admin/packs", "/admin/feeds", "/admin/members", "/admin/categories"}) {
            mvc.perform(get(url).cookie(loginCookie(admin))).andExpect(status().isOk());
        }
    }

    @Test
    void 팩을_내리면_API_목록에서_빠진다() throws Exception {
        Member admin = member(Role.ADMIN);
        Pack pack = pack(member(Role.USER));

        mvc.perform(post("/admin/packs/{id}/delete", pack.getId()).cookie(loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/api/starterPack/packs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packs[*].id", not(hasItem(pack.getId().intValue()))));
    }

    @Test
    void 후기를_내리면_API_목록에서_빠진다() throws Exception {
        Member admin = member(Role.ADMIN);
        Feed review = review(member(Role.USER));

        mvc.perform(post("/admin/feeds/{id}/delete", review.getId()).cookie(loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/api/feeds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].feedId", not(hasItem(review.getId().intValue()))));
    }

    @Test
    void 회원_활성을_끄고_다시_켠다() throws Exception {
        Member admin = member(Role.ADMIN);
        Member target = member(Role.USER);

        mvc.perform(post("/admin/members/{userId}/toggle-active", target.getUserId())
                        .cookie(loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(memberRepository.findById(target.getUserId()).orElseThrow().getIsActive()).isFalse();

        mvc.perform(post("/admin/members/{userId}/toggle-active", target.getUserId())
                        .cookie(loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(memberRepository.findById(target.getUserId()).orElseThrow().getIsActive()).isTrue();
    }

    @Test
    void 일반_회원은_관리자_화면에_못_들어간다() throws Exception {
        mvc.perform(get("/admin/packs").cookie(loginCookie(member(Role.USER))))
                .andExpect(status().isForbidden());
    }
}
