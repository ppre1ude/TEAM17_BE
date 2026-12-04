package com.starterpack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.starterpack.config.AdminAccountInitializer;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Role;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.pack.entity.Pack;
import com.starterpack.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 처음 데이터(V2__seed.sql)와 운영 계정. 값은 프론트엔드 목 시드(seed.json)에서 온다. */
class SeedTest extends IntegrationTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired MemberRepository memberRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private Member admin() {
        return memberRepository.findById(1L).orElseThrow();
    }

    @Test
    void 취미_6개가_프론트엔드와_같은_번호다() {
        assertThat(jdbc.queryForList("select name from category where id <= 6 order by id", String.class))
                .containsExactly("베이킹", "캠핑", "러닝", "독서", "헬스", "요리");
    }

    @Test
    void 팩_17개와_품목_83개가_운영_계정의_글이다() throws Exception {
        String body = mvc.perform(get("/api/starterPack/packs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> seeds = JsonPath.read(body, "$.packs[?(@.id <= 17)]");

        assertThat(seeds).hasSize(17).allSatisfy(pack -> {
            assertThat(pack.get("authorNickname")).isEqualTo("장비빨");
            assertThat(pack.get("memberId")).isEqualTo(1);
            assertThat(pack.get("mainImageUrl")).isEqualTo("");
        });
        assertThat(jdbc.queryForObject("select count(*) from pack_item where pack_id <= 17", Integer.class))
                .isEqualTo(83);

        mvc.perform(get("/api/starterPack/packs/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("솔로 캠핑 최소 구성"))
                .andExpect(jsonPath("$.categoryName").value("캠핑"))
                .andExpect(jsonPath("$.price").value(228600))
                .andExpect(jsonPath("$.items.length()").value(6))
                .andExpect(jsonPath("$.items[0].price").value(69900))
                .andExpect(jsonPath("$.hashtags[0].hashtagName").value("솔로캠핑"))
                .andExpect(jsonPath("$.hashtags[1].hashtagName").value("가성비"))
                .andExpect(jsonPath("$.hashtags[2].hashtagName").value("데카트론"));
    }

    @Test
    void 시드_팩의_작성_시각은_시드의_값이다() throws Exception {
        mvc.perform(get("/api/starterPack/packs/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.createdAt").value("2026-11-30T09:00:00"))
                .andExpect(jsonPath("$.updatedAt").value("2026-11-30T09:00:00"));
    }

    @Test
    void 데모_계정이_있고_비밀번호가_없다() throws Exception {
        Member demo = memberRepository.findFirstByProvider(Member.Provider.DEMO).orElseThrow();

        assertThat(demo.getUserId()).isEqualTo(2L);
        assertThat(demo.getNickname()).isEqualTo("데모 계정");
        assertThat(demo.getRole()).isEqualTo(Role.USER);
        assertThat(demo.getEmail()).isNull();
        assertThat(demo.getPassword()).isNull();
        mvc.perform(post("/api/auth/demo")).andExpect(status().isOk());
    }

    @Test
    void 설정값이_있으면_운영_계정으로_로그인된다() throws Exception {
        // application-test.yml 의 admin.email, admin.password
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@example.com\",\"password\":\"test-admin-password\"}"))
                .andExpect(status().isOk());
        assertThat(admin().getNickname()).isEqualTo("장비빨");
        assertThat(admin().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void 설정값이_없으면_운영_계정의_이메일은_비어_있다() {
        admin().setEmail(null);
        admin().setPassword(null);
        em.flush();

        new AdminAccountInitializer(memberRepository, passwordEncoder, "", "").run(null);
        new AdminAccountInitializer(memberRepository, passwordEncoder, "only-email@example.com", "").run(null);
        new AdminAccountInitializer(memberRepository, passwordEncoder, "", "only-password").run(null);
        em.flush();
        em.clear();

        assertThat(admin().getEmail()).isNull();
        assertThat(admin().getPassword()).isNull();
    }

    @Test
    void 운영_계정_이메일을_다른_회원이_쓰고_있으면_서버는_뜨고_운영_계정은_그대로다() {
        Member other = fx.member("먼저온회원");
        String before = admin().getEmail();

        new AdminAccountInitializer(memberRepository, passwordEncoder, other.getEmail(), "some-password").run(null);
        em.flush();
        em.clear();

        assertThat(admin().getEmail()).isEqualTo(before);
    }

    @Test
    void 새로_만든_회원과_팩의_번호는_시드_뒤에_이어진다() {
        Member member = fx.member("새회원");
        Pack pack = fx.pack(member);

        assertThat(member.getUserId()).isGreaterThan(2L);
        assertThat(pack.getId()).isGreaterThan(17L);
        assertThat(pack.getCategory().getId()).isGreaterThan(6L);
        assertThat(pack.getItems().get(0).getId()).isGreaterThan(83L);
    }

    @Test
    void 운영_비밀번호가_72바이트를_넘으면_서버는_뜨고_운영_계정은_그대로다() {
        String before = admin().getPassword();

        // BCrypt 는 72바이트까지만 받는다. 한글 25자는 75바이트다.
        new AdminAccountInitializer(memberRepository, passwordEncoder, "admin@example.com", "가".repeat(25)).run(null);
        em.flush();
        em.clear();

        assertThat(admin().getPassword()).isEqualTo(before);
    }

    @Test
    void 운영_이메일이_칸보다_길면_서버는_뜨고_운영_계정은_그대로다() {
        String before = admin().getEmail();

        new AdminAccountInitializer(memberRepository, passwordEncoder, "a".repeat(89) + "@example.com", "some-password")
                .run(null);
        em.flush();
        em.clear();

        assertThat(admin().getEmail()).isEqualTo(before);
    }
}
