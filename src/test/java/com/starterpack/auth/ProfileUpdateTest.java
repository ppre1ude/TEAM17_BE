package com.starterpack.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.starterpack.exception.BusinessException;
import com.starterpack.exception.ErrorCode;
import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.member.service.MemberService;
import com.starterpack.support.ContractAssert;
import com.starterpack.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.Cookie;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

class ProfileUpdateTest extends IntegrationTest {

    @Autowired ObjectMapper json;
    @Autowired MemberRepository memberRepository;
    @Autowired MemberService memberService;
    @PersistenceContext EntityManager em;

    private ResultActions update(Member member, Map<String, Object> body) throws Exception {
        return mvc.perform(patch("/api/auth/me").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))
                .cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"));
    }

    private ResultActions update(Member member, String nickname, String bio, String profileImageUrl)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("nickname", nickname);
        body.put("bio", bio);
        body.put("profileImageUrl", profileImageUrl);
        return update(member, body);
    }

    private static String photoOf(Member member) {
        return photoOf(member.getUserId(), "profile");
    }

    private static String photoOf(Long userId, String dir) {
        return "/api/files/" + dir + "/" + userId + "-" + UUID.randomUUID() + ".jpg";
    }

    /** 실제 요청처럼 DB 에 쓰고(유일 제약도 이때 걸린다) DB 에서 다시 읽는다. */
    private Member reloaded(Member member) {
        em.flush();
        em.clear();
        return memberRepository.findById(member.getUserId()).orElseThrow();
    }

    private void verifyDeleted(String fileUrl) {
        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().key()).isEqualTo(fileUrl.substring("/api/files/".length()));
    }

    @Test
    void 닉네임_소개_사진을_고치고_내_정보를_돌려준다() throws Exception {
        Member member = fx.member("민수");
        String photo = photoOf(member);

        ResultActions result = update(member, "새이름", "주말마다 달립니다", photo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(member.getUserId()))
                .andExpect(jsonPath("$.nickname").value("새이름"))
                .andExpect(jsonPath("$.bio").value("주말마다 달립니다"))
                .andExpect(jsonPath("$.profileImageUrl").value(photo));
        ContractAssert.hasExactKeys(result, "$", "userId", "email", "nickname", "profileImageUrl", "provider", "bio");

        Member after = reloaded(member);
        assertThat(after.getNickname()).isEqualTo("새이름");
        assertThat(after.getBio()).isEqualTo("주말마다 달립니다");
        assertThat(after.getProfileImageUrl()).isEqualTo(photo);
    }

    /** 데모 계정의 닉네임("데모 계정")에는 빈칸이 있어 가입 규칙에 맞지 않는다. */
    @Test
    void 닉네임을_그대로_두면_규칙을_검사하지_않는다() throws Exception {
        Member demo = fx.demo();

        update(demo, demo.getNickname(), "소개만 고침", "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("데모 계정"))
                .andExpect(jsonPath("$.bio").value("소개만 고침"));
    }

    @Test
    void 닉네임_규칙에_맞지_않으면_400() throws Exception {
        Member member = fx.member("민수");

        for (String nickname : new String[] {"a", "빈 칸", "가".repeat(21), ""}) {
            update(member, nickname, "", "").andExpect(status().isBadRequest());
        }
        assertThat(reloaded(member).getNickname()).isEqualTo("민수");
    }

    @Test
    void 남이_쓰는_닉네임이면_409() throws Exception {
        fx.member("지수");
        Member member = fx.member("민수");

        update(member, "지수", "", "")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 사용 중인 닉네임입니다."));
    }

    /** MySQL 은 대소문자를 가리지 않고 비교한다. 나를 빼지 않으면 내 행과 겹친다고 나온다. */
    @Test
    void 대소문자만_바꿔도_저장된다() throws Exception {
        Member member = fx.member("abc");

        update(member, "ABC", "", "").andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("ABC"));

        assertThat(reloaded(member).getNickname()).isEqualTo("ABC");
    }

    @Test
    void 소개는_앞뒤_빈칸을_떼고_빈_글자면_비운다() throws Exception {
        Member member = fx.member("민수");

        update(member, "민수", "  주말마다 달립니다  ", "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("주말마다 달립니다"));
        update(member, "민수", "  ", "").andExpect(status().isOk()).andExpect(jsonPath("$.bio").value(""));

        assertThat(reloaded(member).getBio()).isNull();
    }

    @Test
    void 소개가_50자를_넘거나_줄바꿈이_있으면_400() throws Exception {
        Member member = fx.member("민수");

        update(member, "민수", "가".repeat(51), "").andExpect(status().isBadRequest());
        update(member, "민수", "a\nb", "").andExpect(status().isBadRequest());
        update(member, "민수", "a\rb", "").andExpect(status().isBadRequest());
        update(member, "민수", "가".repeat(50), "").andExpect(status().isOk());
        // 글자 수는 코드 포인트로 센다. 이모지 50개는 UTF-16 으로 100칸이다.
        update(member, "민수", "😀".repeat(50), "").andExpect(status().isOk());
        assertThat(reloaded(member).getBio()).isEqualTo("😀".repeat(50));
    }

    @Test
    void 사진을_비우면_전_파일을_지운다() throws Exception {
        Member member = fx.member("민수");
        String old = photoOf(member);
        member.setProfileImageUrl(old);

        update(member, "민수", "", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(""));

        assertThat(reloaded(member).getProfileImageUrl()).isNull();
        verifyDeleted(old);
    }

    @Test
    void 사진을_바꾸면_전_파일을_지운다() throws Exception {
        Member member = fx.member("민수");
        String old = photoOf(member);
        String replaced = photoOf(member);
        member.setProfileImageUrl(old);

        update(member, "민수", "", replaced).andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(replaced));

        verifyDeleted(old);
    }

    /** 카카오가 준 바깥 주소는 우리 규칙에 맞지 않지만, 바꾸지 않으면 그대로 둔다. */
    @Test
    void 사진이_그대로면_파일을_지우지_않는다() throws Exception {
        Member member = fx.member("민수");
        String kakaoPhoto = "https://img.example.test/kakao.jpg";
        member.setProfileImageUrl(kakaoPhoto);

        update(member, "민수", "소개", kakaoPhoto).andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(kakaoPhoto));

        verify(s3, never()).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void 남의_사진_주소나_다른_폴더의_주소는_400() throws Exception {
        Member other = fx.member("지수");
        Member member = fx.member("민수");
        String old = photoOf(member);
        member.setProfileImageUrl(old);

        for (String photo : new String[] {
                photoOf(other),
                photoOf(member.getUserId(), "packs"),
                "https://img.example.test/a.jpg"}) {
            update(member, "민수", "", photo).andExpect(status().isBadRequest());
        }

        assertThat(reloaded(member).getProfileImageUrl()).isEqualTo(old);
        verify(s3, never()).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void 칸이_빠지면_400() throws Exception {
        Member member = fx.member("민수");

        update(member, Map.of("nickname", "민수", "profileImageUrl", "")).andExpect(status().isBadRequest());
        update(member, Map.of("bio", "", "profileImageUrl", "")).andExpect(status().isBadRequest());
        update(member, Map.of("nickname", "민수", "bio", "")).andExpect(status().isBadRequest());
    }

    @Test
    void CSRF_토큰이_없으면_403_로그인하지_않으면_401() throws Exception {
        Member member = fx.member("민수");
        MockHttpServletRequestBuilder request = patch("/api/auth/me").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("nickname", "민수", "bio", "", "profileImageUrl", "")));

        mvc.perform(patch("/api/auth/me").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nickname", "민수", "bio", "", "profileImageUrl", "")))
                        .cookie(fx.loginCookie(member)))
                .andExpect(status().isForbidden());
        mvc.perform(request.cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isUnauthorized());
        assertThat(member.getBio()).isNull();
    }

    /** 탈퇴가 먼저 끝난 뒤에 닿은 저장. 로그인 검사를 지난 뒤에 탈퇴가 끝나면 여기까지 온다. */
    @Test
    void 탈퇴한_회원의_정보는_고치지_않는다() {
        Member member = fx.member("민수");
        member.withdraw();

        assertThatThrownBy(() -> memberService.updateProfile(member.getUserId(), "새이름", "소개", ""))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.MEMBER_NOT_FOUND));
        assertThat(reloaded(member).getBio()).isNull();
    }
}
