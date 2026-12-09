package com.starterpack.member;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.starterpack.member.entity.Member;
import com.starterpack.support.ContractAssert;
import com.starterpack.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class MemberProfileApiTest extends IntegrationTest {

    private ResultActions profile(Long userId) throws Exception {
        return mvc.perform(get("/api/members/" + userId));
    }

    @Test
    void 로그인_없이_회원_한_명을_받는다() throws Exception {
        Member member = fx.member("민수");
        member.setProfileImageUrl("/api/files/profile/1-a.jpg");
        member.setBio("주말마다 달립니다");

        profile(member.getUserId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(member.getUserId()))
                .andExpect(jsonPath("$.nickname").value("민수"))
                .andExpect(jsonPath("$.profileImageUrl").value("/api/files/profile/1-a.jpg"))
                .andExpect(jsonPath("$.bio").value("주말마다 달립니다"));
    }

    @Test
    void 사진과_소개가_없으면_빈_글자다() throws Exception {
        profile(fx.member("민수").getUserId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value(""))
                .andExpect(jsonPath("$.bio").value(""));
    }

    @Test
    void 응답에_이메일과_가입_방법이_없다() throws Exception {
        ResultActions result = profile(fx.member("민수").getUserId())
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.provider").doesNotExist());

        ContractAssert.hasExactKeys(result, "$", "userId", "nickname", "profileImageUrl", "bio");
    }

    @Test
    void 없는_번호는_404() throws Exception {
        profile(999_999L).andExpect(status().isNotFound());
    }

    @Test
    void 탈퇴한_회원은_404() throws Exception {
        Member member = fx.member("떠난회원");
        member.withdraw();

        profile(member.getUserId()).andExpect(status().isNotFound());
    }

    @Test
    void 관리자가_비활성화한_회원은_200() throws Exception {
        Member member = fx.member("꺼진회원");
        member.setIsActive(false);

        profile(member.getUserId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("꺼진회원"));
    }
}
