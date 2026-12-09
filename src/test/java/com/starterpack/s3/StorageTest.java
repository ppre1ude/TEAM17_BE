package com.starterpack.s3;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.member.entity.Member;
import com.starterpack.s3.service.S3Service;
import com.starterpack.support.ContractAssert;
import com.starterpack.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

class StorageTest extends IntegrationTest {

    private static final String UUID = "123e4567-e89b-12d3-a456-426614174000";
    // 서명 시각에 따라 SDK 가 만료를 1초 내려 적기도 한다(599, 3599).
    /** 새 Railway 버킷은 버킷 이름이 주소 앞에 붙는다(application-test.yml 의 endpoint 와 bucket). */
    private static final String BUCKET_URL = "http://test-bucket.localhost:9000/";

    @Autowired S3Service s3Service;
    @Autowired JwtTokenUtil jwtTokenUtil;

    private ResultActions presign(Member member, String dirName, String body) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/s3/presigned-urls").queryParam("dirName", dirName)
                .contentType(MediaType.APPLICATION_JSON).content(body)
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
        return mvc.perform(member == null ? request
                : request.cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")));
    }

    private static String file(String contentType) {
        return "{\"files\":[{\"fileName\":\"../../evil.svg\",\"contentType\":\"" + contentType + "\"}]}";
    }

    @Test
    void 올릴_주소와_fileUrl을_준다() throws Exception {
        Member member = fx.member("올리는회원");

        ResultActions result = presign(member, "packs", file("image/jpeg")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        ContractAssert.hasExactKeys(result, "$[0]", "presignedUrl", "fileUrl");
        String body = result.andReturn().getResponse().getContentAsString();
        String fileUrl = JsonPath.read(body, "$[0].fileUrl");
        String presignedUrl = JsonPath.read(body, "$[0].presignedUrl");
        assertThat(fileUrl).matches("^/api/files/packs/" + member.getUserId() + "-[0-9a-f-]{36}\\.jpg$");
        assertThat(presignedUrl)
                .startsWith(BUCKET_URL + fileUrl.substring("/api/files/".length()) + "?")
                .containsPattern("X-Amz-Expires=(599|600)&")
                .contains("X-Amz-SignedHeaders=content-type%3Bhost")
                .doesNotContainIgnoringCase("x-amz-acl")
                .doesNotContain("evil");
    }

    @Test
    void 사진마다_주소를_하나씩_준다() throws Exception {
        presign(fx.member("올리는회원"), "feed", "{\"files\":[{\"fileName\":\"a.png\",\"contentType\":\"image/png\"},"
                + "{\"fileName\":\"b.webp\",\"contentType\":\"image/webp\"}]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].fileUrl").value(org.hamcrest.Matchers.matchesPattern("^/api/files/feed/.+\\.png$")))
                .andExpect(jsonPath("$[1].fileUrl").value(org.hamcrest.Matchers.matchesPattern("^/api/files/feed/.+\\.webp$")));
    }

    @Test
    void 모르는_dirName은_400() throws Exception {
        Member member = fx.member("올리는회원");

        for (String dirName : new String[] {"reviews", "../x", "", "packs/x"}) {
            presign(member, dirName, file("image/jpeg")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    @Test
    void 모르는_contentType은_400() throws Exception {
        Member member = fx.member("올리는회원");

        for (String contentType : new String[] {"image/svg+xml", "text/html", ""}) {
            presign(member, "packs", file(contentType)).andExpect(status().isBadRequest());
        }
        presign(member, "packs", "{\"files\":[{\"fileName\":\"a.jpg\"}]}").andExpect(status().isBadRequest());
        presign(member, "packs", "{}").andExpect(status().isBadRequest());
    }

    @Test
    void 로그인_안_하면_401() throws Exception {
        presign(null, "packs", file("image/jpeg")).andExpect(status().isUnauthorized());
    }

    @Test
    void 데모_계정도_올릴_주소를_받는다() throws Exception {
        presign(fx.demo(), "feed", file("image/gif")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].presignedUrl").isNotEmpty());
    }

    @Test
    void profile_폴더의_올릴_주소와_보기_주소를_준다() throws Exception {
        Member member = fx.member("올리는회원");

        String body = presign(member, "profile", file("image/jpeg")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String fileUrl = JsonPath.read(body, "$[0].fileUrl");

        assertThat(fileUrl).matches("^/api/files/profile/" + member.getUserId() + "-[0-9a-f-]{36}\\.jpg$");
        mvc.perform(get(fileUrl))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.startsWith(BUCKET_URL + fileUrl.substring("/api/files/".length()) + "?")));
    }

    @Test
    void 보기_주소로_302_이동한다() throws Exception {
        mvc.perform(get("/api/files/packs/7-" + UUID + ".jpg"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.startsWith(BUCKET_URL + "packs/7-" + UUID + ".jpg?")))
                .andExpect(header().string("Location", org.hamcrest.Matchers.matchesPattern(".*X-Amz-Expires=(3599|3600)&.*")))
                .andExpect(header().string("Cache-Control", "private, max-age=1800"));
    }

    @Test
    void 모양이_틀린_키는_404() throws Exception {
        for (String path : new String[] {"packs/x.jpg", "other/1-" + UUID + ".jpg", "packs/1-" + UUID + ".svg",
                "packs/1-" + UUID, "packs/-" + UUID + ".jpg"}) {
            mvc.perform(get("/api/files/" + path)).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/files/packs/1-" + UUID + ".jpg/extra")).andExpect(status().isNotFound());
    }

    @Test
    void 사진_요청에는_로그인_쿠키를_새로_붙이지_않는다() throws Exception {
        Member member = fx.member("보는회원");
        Cookie refresh = new Cookie("refresh_token", jwtTokenUtil.createRefreshToken(member.getUserId()));

        MockHttpServletResponse response = mvc.perform(get("/api/files/packs/7-" + UUID + ".jpg").cookie(refresh))
                .andExpect(status().isFound()).andReturn().getResponse();

        assertThat(response.getHeaders("Set-Cookie")).isEmpty();
    }

    @Test
    void isOwnFileUrl은_남의_번호면_거짓() {
        String mine = "/api/files/packs/7-" + UUID + ".jpg";

        assertThat(s3Service.isOwnFileUrl(mine, "packs", 7L)).isTrue();
        assertThat(s3Service.isOwnFileUrl(mine, "packs", 8L)).isFalse();
        assertThat(s3Service.isOwnFileUrl(mine, "packs", 77L)).isFalse();
        assertThat(s3Service.isOwnFileUrl(mine, "feed", 7L)).isFalse();
        assertThat(s3Service.isOwnFileUrl("https://evil.example/api/files/packs/7-" + UUID + ".jpg", "packs", 7L))
                .isFalse();
        assertThat(s3Service.isOwnFileUrl("/api/files/packs/7-" + UUID + ".jpg?x=1", "packs", 7L)).isFalse();
        assertThat(s3Service.isOwnFileUrl(null, "packs", 7L)).isFalse();
    }

    @Test
    void deleteByFileUrl은_우리_주소만_지운다() {
        s3Service.deleteByFileUrl("https://images.example.com/a.jpg");
        s3Service.deleteByFileUrl("/api/files/packs/../secret");
        s3Service.deleteByFileUrl("");
        s3Service.deleteByFileUrl(null);
        verifyNoInteractions(s3);

        s3Service.deleteByFileUrl("/api/files/feed/7-" + UUID + ".png");

        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().bucket()).isEqualTo("test-bucket");
        assertThat(request.getValue().key()).isEqualTo("feed/7-" + UUID + ".png");
    }

    @Test
    void 저장소가_실패해도_예외를_던지지_않는다() {
        given(s3.deleteObject(any(DeleteObjectRequest.class)))
                .willThrow(SdkClientException.create("저장소 연결 실패"));

        assertThatCode(() -> s3Service.deleteByFileUrl("/api/files/feed/7-" + UUID + ".png"))
                .doesNotThrowAnyException();
    }

    @Test
    void 한_번에_열_장까지만_올릴_주소를_준다() throws Exception {
        Member member = fx.member("올리는회원");
        String one = "{\"fileName\":\"a.jpg\",\"contentType\":\"image/jpeg\"}";

        presign(member, "packs", "{\"files\":[" + (one + ",").repeat(9) + one + "]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10));
        presign(member, "packs", "{\"files\":[" + (one + ",").repeat(10) + one + "]}")
                .andExpect(status().isBadRequest());
    }
}
