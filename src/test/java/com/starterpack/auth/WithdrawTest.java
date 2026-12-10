package com.starterpack.auth;

import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import org.mockito.ArgumentCaptor;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.starterpack.auth.dto.KakaoUserInfoResponseDto;
import com.starterpack.auth.dto.KakaoUserInfoResponseDto.KakaoAccount;
import com.starterpack.auth.dto.KakaoUserInfoResponseDto.Profile;
import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.exception.KakaoServerException;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Member.Provider;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

class WithdrawTest extends IntegrationTest {

    @Autowired ObjectMapper json;
    @Autowired MemberRepository memberRepository;
    @Autowired JwtTokenUtil jwtTokenUtil;
    @PersistenceContext EntityManager em;

    private ResultActions withdraw(Member member) throws Exception {
        return mvc.perform(delete("/api/auth/me")
                .cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"));
    }

    private ResultActions signup(String email, String nickname) throws Exception {
        return mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "password1234",
                        "nickname", nickname))));
    }

    private Member kakaoMember(String kakaoId, String nickname) {
        Member member = Member.createUser(null, null, nickname, Provider.KAKAO, kakaoId);
        member.setProfileImageUrl("https://img.example.test/" + kakaoId + ".jpg");
        return memberRepository.save(member);
    }

    /** 실제 요청처럼 DB 에 쓰고(유일 제약도 이때 걸린다) DB 에서 다시 읽는다. */
    private Member reloaded(Member member) {
        em.flush();
        em.clear();
        return memberRepository.findById(member.getUserId()).orElseThrow();
    }

    @Test
    void 탈퇴하면_사람을_알아볼_칸이_지워진다() throws Exception {
        signup("bye@example.com", "떠나는회원").andExpect(status().isCreated());
        Member member = memberRepository.findByEmail("bye@example.com").orElseThrow();
        member.setProfileImageUrl("/api/files/profile/1.jpg");

        withdraw(member).andExpect(status().isNoContent());

        Member after = reloaded(member);
        assertThat(after.getEmail()).isNull();
        assertThat(after.getPassword()).isNull();
        assertThat(after.getProviderId()).isNull();
        assertThat(after.getProfileImageUrl()).isNull();
        assertThat(after.getNickname()).startsWith("withdrawn-").doesNotContain("떠나는회원");
        assertThat(after.getIsActive()).isFalse();
        assertThat(after.getWithdrawnAt()).isNotNull();
    }

    @Test
    void 탈퇴하면_소개도_지워진다() throws Exception {
        Member member = fx.member("떠나는회원");
        member.setBio("소개");

        withdraw(member).andExpect(status().isNoContent());

        assertThat(reloaded(member).getBio()).isNull();
    }

    @Test
    void 누가_탈퇴_닉네임_모양을_먼저_차지해도_탈퇴된다() throws Exception {
        Member member = fx.member("떠나는회원");
        // 닉네임 유일 제약은 대소문자를 가리지 않는다.
        fx.member("Withdrawn-" + member.getUserId());

        withdraw(member).andExpect(status().isNoContent());

        assertThat(reloaded(member).getIsActive()).isFalse();
    }

    @Test
    void 탈퇴하면_쿠키가_지워지고_그_토큰으로_못_들어온다() throws Exception {
        Member member = fx.member("떠나는회원");
        Cookie access = fx.loginCookie(member);
        Cookie refresh = new Cookie("refresh_token", jwtTokenUtil.createRefreshToken(member.getUserId()));

        MockHttpServletResponse response = withdraw(member).andExpect(status().isNoContent())
                .andReturn().getResponse();

        assertThat(response.getHeaders("Set-Cookie"))
                .anySatisfy(header -> assertThat(header).startsWith("jwt_token=;").contains("Max-Age=0"))
                .anySatisfy(header -> assertThat(header).startsWith("refresh_token=;").contains("Max-Age=0"));
        mvc.perform(get("/api/auth/me").cookie(access, refresh)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").cookie(refresh)).andExpect(status().isUnauthorized());
    }

    @Test
    void 같은_이메일로_다시_가입하면_새_회원이다() throws Exception {
        signup("again@example.com", "다시올회원").andExpect(status().isCreated());
        Member first = memberRepository.findByEmail("again@example.com").orElseThrow();
        withdraw(first).andExpect(status().isNoContent());

        signup("again@example.com", "다시올회원").andExpect(status().isCreated())
                .andExpect(jsonPath("$.nickname").value("다시올회원"));

        Member second = memberRepository.findByEmail("again@example.com").orElseThrow();
        assertThat(second.getUserId()).isNotEqualTo(first.getUserId());
        assertThat(second.getIsActive()).isTrue();
    }

    @Test
    void 같은_카카오_계정으로_다시_들어오면_새_회원이다() throws Exception {
        Member first = kakaoMember("12345", "민수");
        withdraw(first).andExpect(status().isNoContent());
        given(kakao.fetchAccessToken("c1")).willReturn("kakao-access");
        given(kakao.fetchUserInfo("kakao-access")).willReturn(
                new KakaoUserInfoResponseDto(12345L, new KakaoAccount(new Profile("민수", null))));

        mvc.perform(get("/api/auth/kakao/callback").queryParam("code", "c1").queryParam("state", "n1:/")
                        .cookie(new Cookie("kakao_state", "n1")))
                .andExpect(status().isFound());

        Member second = memberRepository.findByProviderAndProviderId(Provider.KAKAO, "12345").orElseThrow();
        assertThat(second.getUserId()).isNotEqualTo(first.getUserId());
        assertThat(second.getNickname()).isEqualTo("민수");
    }

    @Test
    void 카카오_회원은_연결_끊기를_부른다() throws Exception {
        Member member = kakaoMember("12345", "민수");

        withdraw(member).andExpect(status().isNoContent());

        verify(kakao).unlink("12345");
    }

    @Test
    void 이메일_회원은_연결_끊기를_부르지_않는다() throws Exception {
        withdraw(fx.member("이메일회원")).andExpect(status().isNoContent());

        verify(kakao, never()).unlink(any());
    }

    @Test
    void 연결_끊기가_실패해도_탈퇴된다() throws Exception {
        Member member = kakaoMember("12345", "민수");
        willThrow(new KakaoServerException("카카오 서버 오류")).given(kakao).unlink("12345");

        withdraw(member).andExpect(status().isNoContent());

        assertThat(reloaded(member).getIsActive()).isFalse();
        assertThat(reloaded(member).getProviderId()).isNull();
    }

    @Test
    void 데모_계정은_403() throws Exception {
        Member demo = fx.demo();

        withdraw(demo).andExpect(status().isForbidden()).andExpect(jsonPath("$.message").isNotEmpty());

        assertThat(reloaded(demo).getIsActive()).isTrue();
        assertThat(reloaded(demo).getNickname()).isEqualTo("데모 계정");
    }

    @Test
    void 운영_계정은_403() throws Exception {
        Member admin = fx.admin();

        withdraw(admin).andExpect(status().isForbidden());

        assertThat(reloaded(admin).getIsActive()).isTrue();
        assertThat(reloaded(admin).getEmail()).isNotNull();
    }

    @Test
    void 로그인하지_않으면_401() throws Exception {
        mvc.perform(delete("/api/auth/me").cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 탈퇴한_회원의_displayName은_탈퇴한_회원이다() throws Exception {
        Member member = kakaoMember("777", "민수");
        assertThat(member.displayName()).isEqualTo("민수");
        assertThat(member.displayProfileImageUrl()).isEqualTo("https://img.example.test/777.jpg");
        assertThat(fx.member("사진없음").displayProfileImageUrl()).isEmpty();

        withdraw(member).andExpect(status().isNoContent());

        assertThat(reloaded(member).displayName()).isEqualTo("탈퇴한 회원");
        assertThat(reloaded(member).displayProfileImageUrl()).isEmpty();
    }

    @Test
    void 관리자가_비활성화한_회원의_displayName은_닉네임_그대로다() {
        Member member = fx.member("쉬는회원");
        member.setIsActive(false);

        assertThat(member.displayName()).isEqualTo("쉬는회원");
    }

    @Test
    void 관리자가_탈퇴한_회원을_되살릴_수_없다() throws Exception {
        Member member = fx.member("떠나는회원");
        withdraw(member).andExpect(status().isNoContent());

        mvc.perform(post("/admin/members/{id}/toggle-active", member.getUserId())
                        .cookie(fx.loginCookie(fx.admin())).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(reloaded(member).getIsActive()).isFalse();
    }

    @Test
    void 관리자는_운영_계정을_비활성화할_수_없다() throws Exception {
        Member admin = fx.admin();

        mvc.perform(post("/admin/members/{id}/toggle-active", admin.getUserId())
                        .cookie(fx.loginCookie(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(reloaded(admin).getIsActive()).isTrue();
    }

    @Test
    void 관리자_회원_목록은_탈퇴한_회원에_되살리기_버튼을_그리지_않는다() throws Exception {
        Member member = fx.member("떠나는회원");
        withdraw(member).andExpect(status().isNoContent());

        String html = mvc.perform(get("/admin/members").cookie(fx.loginCookie(fx.admin())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(html).contains("탈퇴").doesNotContain("/admin/members/" + member.getUserId() + "/toggle-active");
    }

    @Test
    void 탈퇴하면_올린_프로필_사진_파일을_지운다() throws Exception {
        Member member = fx.member("떠나는회원");
        String photo = "/api/files/profile/" + member.getUserId() + "-" + UUID.randomUUID() + ".jpg";
        member.setProfileImageUrl(photo);

        withdraw(member).andExpect(status().isNoContent());

        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().key()).isEqualTo(photo.substring("/api/files/".length()));
    }

    @Test
    void 카카오가_준_사진_주소는_지우려_하지_않는다() throws Exception {
        Member member = kakaoMember("7001", "카카오회원");

        withdraw(member).andExpect(status().isNoContent());

        verify(s3, never()).deleteObject(any(DeleteObjectRequest.class));
    }
}
