package com.starterpack.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.starterpack.auth.dto.KakaoUserInfoResponseDto;
import com.starterpack.auth.dto.KakaoUserInfoResponseDto.KakaoAccount;
import com.starterpack.auth.dto.KakaoUserInfoResponseDto.Profile;
import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.exception.KakaoServerException;
import com.starterpack.member.entity.Member;
import com.starterpack.member.entity.Member.Provider;
import com.starterpack.member.entity.Role;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

class KakaoLoginTest extends IntegrationTest {

    private static final String FRONT = "http://localhost:5173";
    private static final String NONCE = "3f1c9a52-test-nonce";

    @Autowired MemberRepository memberRepository;
    @Autowired JwtTokenUtil jwtTokenUtil;

    /** 카카오가 code 에 대해 이 회원 번호와 닉네임을 돌려주는 것처럼 꾸민다. */
    private void kakaoKnows(String code, long kakaoId, String nickname) {
        given(kakao.fetchAccessToken(code)).willReturn("access-" + code);
        given(kakao.fetchUserInfo("access-" + code)).willReturn(new KakaoUserInfoResponseDto(kakaoId,
                new KakaoAccount(new Profile(nickname, "https://img.example.test/" + kakaoId + ".jpg"))));
    }

    /** 화면이 하듯 확인 값을 kakao_state 쿠키와 state 앞머리에 싣고 돌아온다. */
    private ResultActions login(String code, String returnPath) throws Exception {
        return mvc.perform(get("/api/auth/kakao/callback").queryParam("code", code)
                .queryParam("state", NONCE + ":" + returnPath).cookie(new Cookie("kakao_state", NONCE)));
    }

    private ResultActions login(String code) throws Exception {
        return login(code, "/");
    }

    private static void assertNotLoggedIn(MockHttpServletResponse response) {
        assertThat(response.getCookie("jwt_token")).isNull();
        assertThat(response.getCookie("refresh_token")).isNull();
    }

    private Member kakaoMember(long kakaoId) {
        return memberRepository.findByProviderAndProviderId(Provider.KAKAO, String.valueOf(kakaoId)).orElseThrow();
    }

    @Test
    void 처음_온_카카오_회원은_가입되고_state_경로로_돌아간다() throws Exception {
        kakaoKnows("c1", 1001, "민수");

        MockHttpServletResponse response = login("c1", "/starterpack/3")
                .andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/starterpack/3"))
                .andReturn().getResponse();

        Member member = kakaoMember(1001);
        assertThat(member.getNickname()).isEqualTo("민수");
        assertThat(member.getEmail()).isNull();
        assertThat(member.getPassword()).isNull();
        assertThat(member.getRole()).isEqualTo(Role.USER);
        assertThat(member.getProfileImageUrl()).isEqualTo("https://img.example.test/1001.jpg");
        assertThat(jwtTokenUtil.parseAccess(response.getCookie("jwt_token").getValue())).contains(member.getUserId());
        assertThat(jwtTokenUtil.parseRefresh(response.getCookie("refresh_token").getValue()))
                .contains(member.getUserId());
        assertThat(response.getHeaders("Set-Cookie"))
                .anySatisfy(header -> assertThat(header).startsWith("kakao_state=;").contains("Max-Age=0"));
    }

    @Test
    void 가려던_경로의_물음표와_콜론도_그대로_돌아온다() throws Exception {
        kakaoKnows("c1", 1001, "민수");

        login("c1", "/mypage?tab=mine&t=12:30").andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/mypage?tab=mine&t=12:30"));
    }

    @Test
    void 확인_값이_이_브라우저의_쿠키와_다르면_로그인시키지_않는다() throws Exception {
        MockHttpServletResponse response = mvc.perform(get("/api/auth/kakao/callback").queryParam("code", "c1")
                        .queryParam("state", "attacker-nonce:/").cookie(new Cookie("kakao_state", NONCE)))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/login"))
                .andReturn().getResponse();

        assertNotLoggedIn(response);
        verifyNoInteractions(kakao);
    }

    @Test
    void 확인_값_쿠키가_없으면_로그인시키지_않는다() throws Exception {
        for (String state : new String[] {NONCE + ":/", ":/", "/starterpack/3"}) {
            MockHttpServletResponse response = mvc.perform(get("/api/auth/kakao/callback")
                            .queryParam("code", "c1").queryParam("state", state))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", FRONT + "/login"))
                    .andReturn().getResponse();
            assertNotLoggedIn(response);
        }
        mvc.perform(get("/api/auth/kakao/callback").queryParam("code", "c1").cookie(new Cookie("kakao_state", NONCE)))
                .andExpect(header().string("Location", FRONT + "/login"));
        mvc.perform(get("/api/auth/kakao/callback").queryParam("code", "c1").queryParam("state", ":/")
                        .cookie(new Cookie("kakao_state", "")))
                .andExpect(header().string("Location", FRONT + "/login"));
        verifyNoInteractions(kakao);
    }

    @Test
    void 다시_온_카카오_회원은_같은_회원이다() throws Exception {
        kakaoKnows("c1", 1001, "민수");
        kakaoKnows("c2", 1001, "이름바꿈");
        long before = memberRepository.count();

        login("c1").andExpect(status().isFound());
        Long first = kakaoMember(1001).getUserId();
        login("c2").andExpect(status().isFound());

        assertThat(kakaoMember(1001).getUserId()).isEqualTo(first);
        assertThat(memberRepository.count()).isEqualTo(before + 1);
    }

    @Test
    void 닉네임이_쓰이고_있으면_숫자를_붙인다() throws Exception {
        fx.member("민수");
        kakaoKnows("c1", 1001, "민수");
        kakaoKnows("c2", 1002, "민수");

        login("c1").andExpect(status().isFound());
        login("c2").andExpect(status().isFound());

        assertThat(kakaoMember(1001).getNickname()).isEqualTo("민수2");
        assertThat(kakaoMember(1002).getNickname()).isEqualTo("민수3");
    }

    /** 화면은 이 이름으로 탈퇴한 회원을 가린다. 진짜 회원이 이 이름을 가지면 그 회원의 링크가 사라진다. */
    @Test
    void 카카오_닉네임이_탈퇴한_회원이면_숫자를_붙인다() throws Exception {
        kakaoKnows("c1", 1001, "탈퇴한 회원");

        login("c1").andExpect(status().isFound());

        assertThat(kakaoMember(1001).getNickname()).isEqualTo("탈퇴한 회원2");
    }

    /** 데모 계정이 닉네임을 바꿔 둔 사이에 이 이름을 내주면, 데모 계정을 되돌릴 때 유일 제약에 걸린다. */
    @Test
    void 카카오_닉네임이_데모_계정이면_숫자를_붙인다() throws Exception {
        fx.demo().setNickname("다른이름");
        memberRepository.flush();
        kakaoKnows("c1", 1001, "데모 계정");

        login("c1").andExpect(status().isFound());

        assertThat(kakaoMember(1001).getNickname()).isEqualTo("데모 계정2");
    }

    @Test
    void 닉네임이_없으면_임의_닉네임을_붙인다() throws Exception {
        kakaoKnows("c1", 1001, null);

        login("c1").andExpect(status().isFound());

        assertThat(kakaoMember(1001).getNickname()).isNotBlank();
    }

    @Test
    void 이메일_없는_카카오_회원_두_명이_가입된다() throws Exception {
        kakaoKnows("c1", 1001, "하나");
        kakaoKnows("c2", 1002, "둘");

        login("c1").andExpect(status().isFound());
        login("c2").andExpect(status().isFound());
        memberRepository.flush();

        assertThat(kakaoMember(1001).getEmail()).isNull();
        assertThat(kakaoMember(1002).getEmail()).isNull();
    }

    @Test
    void 같은_카카오_회원_번호는_DB가_한_명만_받는다() {
        memberRepository.saveAndFlush(Member.createUser(null, null, "하나", Provider.KAKAO, "1001"));

        assertThatThrownBy(() -> memberRepository.saveAndFlush(
                Member.createUser(null, null, "둘", Provider.KAKAO, "1001")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void state의_경로가_바깥_주소면_루트로_돌아간다() throws Exception {
        kakaoKnows("c1", 1001, "민수");

        for (String outside : new String[] {"//evil.com", "/\\evil.com", "https://evil.com", ""}) {
            login("c1", outside).andExpect(header().string("Location", FRONT + "/"));
        }
    }

    @Test
    void 사용자가_취소하면_로그인_화면으로_돌아간다() throws Exception {
        MockHttpServletResponse response = mvc.perform(get("/api/auth/kakao/callback")
                        .queryParam("error", "access_denied").queryParam("state", NONCE + ":/starterpack/3")
                        .cookie(new Cookie("kakao_state", NONCE)))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/login"))
                .andReturn().getResponse();

        assertNotLoggedIn(response);
        verifyNoInteractions(kakao);
    }

    @Test
    void 카카오가_실패해도_500이_아니라_로그인_화면으로_간다() throws Exception {
        given(kakao.fetchAccessToken(any())).willThrow(new KakaoServerException("카카오 서버 연결 실패"));

        MockHttpServletResponse response = login("c1")
                .andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/login"))
                .andReturn().getResponse();

        assertNotLoggedIn(response);
    }

    @Test
    void 비활성_카카오_회원은_로그인되지_않는다() throws Exception {
        kakaoKnows("c1", 1001, "민수");
        login("c1").andExpect(status().isFound());
        kakaoMember(1001).setIsActive(false);

        MockHttpServletResponse response = login("c1")
                .andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/login"))
                .andReturn().getResponse();

        assertNotLoggedIn(response);
    }
}
