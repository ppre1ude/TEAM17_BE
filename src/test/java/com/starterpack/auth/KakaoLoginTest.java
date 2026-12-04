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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

class KakaoLoginTest extends IntegrationTest {

    private static final String FRONT = "http://localhost:5173";

    @Autowired MemberRepository memberRepository;
    @Autowired JwtTokenUtil jwtTokenUtil;

    /** 카카오가 code 에 대해 이 회원 번호와 닉네임을 돌려주는 것처럼 꾸민다. */
    private void kakaoKnows(String code, long kakaoId, String nickname) {
        given(kakao.fetchAccessToken(code)).willReturn("access-" + code);
        given(kakao.fetchUserInfo("access-" + code)).willReturn(new KakaoUserInfoResponseDto(kakaoId,
                new KakaoAccount(new Profile(nickname, "https://img.example.test/" + kakaoId + ".jpg"))));
    }

    private ResultActions callback(String query) throws Exception {
        return mvc.perform(get("/api/auth/kakao/callback?" + query));
    }

    private Member kakaoMember(long kakaoId) {
        return memberRepository.findByProviderAndProviderId(Provider.KAKAO, String.valueOf(kakaoId)).orElseThrow();
    }

    @Test
    void 처음_온_카카오_회원은_가입되고_state_경로로_돌아간다() throws Exception {
        kakaoKnows("c1", 1001, "민수");

        MockHttpServletResponse response = callback("code=c1&state=/starterpack/3")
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
    }

    @Test
    void 다시_온_카카오_회원은_같은_회원이다() throws Exception {
        kakaoKnows("c1", 1001, "민수");
        kakaoKnows("c2", 1001, "이름바꿈");

        callback("code=c1").andExpect(status().isFound());
        Long first = kakaoMember(1001).getUserId();
        callback("code=c2").andExpect(status().isFound());

        assertThat(kakaoMember(1001).getUserId()).isEqualTo(first);
        assertThat(memberRepository.count()).isEqualTo(1);
    }

    @Test
    void 닉네임이_쓰이고_있으면_숫자를_붙인다() throws Exception {
        fx.member("민수");
        kakaoKnows("c1", 1001, "민수");
        kakaoKnows("c2", 1002, "민수");

        callback("code=c1").andExpect(status().isFound());
        callback("code=c2").andExpect(status().isFound());

        assertThat(kakaoMember(1001).getNickname()).isEqualTo("민수2");
        assertThat(kakaoMember(1002).getNickname()).isEqualTo("민수3");
    }

    @Test
    void 닉네임이_없으면_임의_닉네임을_붙인다() throws Exception {
        kakaoKnows("c1", 1001, null);

        callback("code=c1").andExpect(status().isFound());

        assertThat(kakaoMember(1001).getNickname()).isNotBlank();
    }

    @Test
    void 이메일_없는_카카오_회원_두_명이_가입된다() throws Exception {
        kakaoKnows("c1", 1001, "하나");
        kakaoKnows("c2", 1002, "둘");

        callback("code=c1").andExpect(status().isFound());
        callback("code=c2").andExpect(status().isFound());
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
    void state가_없거나_바깥_주소면_루트로_돌아간다() throws Exception {
        kakaoKnows("c1", 1001, "민수");

        callback("code=c1").andExpect(header().string("Location", FRONT + "/"));
        callback("code=c1&state=//evil.com").andExpect(header().string("Location", FRONT + "/"));
        callback("code=c1&state=https://evil.com").andExpect(header().string("Location", FRONT + "/"));
    }

    @Test
    void 사용자가_취소하면_로그인_화면으로_돌아간다() throws Exception {
        MockHttpServletResponse response = callback("error=access_denied&state=/starterpack/3")
                .andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/login"))
                .andReturn().getResponse();

        assertThat(response.getHeaders("Set-Cookie")).isEmpty();
        verifyNoInteractions(kakao);
    }

    @Test
    void 카카오가_실패해도_500이_아니라_로그인_화면으로_간다() throws Exception {
        given(kakao.fetchAccessToken(any())).willThrow(new KakaoServerException("카카오 서버 연결 실패"));

        MockHttpServletResponse response = callback("code=c1")
                .andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/login"))
                .andReturn().getResponse();

        assertThat(response.getHeaders("Set-Cookie")).isEmpty();
    }

    @Test
    void 비활성_카카오_회원은_로그인되지_않는다() throws Exception {
        kakaoKnows("c1", 1001, "민수");
        callback("code=c1").andExpect(status().isFound());
        kakaoMember(1001).setIsActive(false);

        MockHttpServletResponse response = callback("code=c1")
                .andExpect(status().isFound())
                .andExpect(header().string("Location", FRONT + "/login"))
                .andReturn().getResponse();

        assertThat(response.getHeaders("Set-Cookie")).isEmpty();
    }

    @Test
    void 탈퇴한_회원의_닉네임_모양은_임의_닉네임으로_바꾼다() throws Exception {
        kakaoKnows("c9", 1009, "withdrawn-7");

        callback("code=c9").andExpect(status().isFound());

        assertThat(kakaoMember(1009).getNickname()).doesNotStartWith("withdrawn-");
    }
}
