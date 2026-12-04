package com.starterpack.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.starterpack.auth.dto.KakaoUserInfoResponseDto;
import com.starterpack.auth.kakao.KakaoApiClient;
import com.starterpack.exception.KakaoAuthException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

class KakaoApiClientTest {

    private static final String TOKEN_URI = "https://kauth.example.test/oauth/token";
    private static final String USER_INFO_URI = "https://kapi.example.test/v2/user/me";
    private static final String UNLINK_URI = "https://kapi.example.test/v1/user/unlink";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final KakaoApiClient client = new KakaoApiClient(builder, "test-client-id", "test-client-secret",
            "test-admin-key", "http://localhost:8080/api/auth/kakao/callback", TOKEN_URI, USER_INFO_URI, UNLINK_URI);

    @Test
    void 토큰_요청에_client_secret과_redirect_uri를_담는다() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", "test-client-id");
        form.add("client_secret", "test-client-secret");
        form.add("redirect_uri", "http://localhost:8080/api/auth/kakao/callback");
        form.add("code", "code-1");
        server.expect(requestTo(TOKEN_URI)).andExpect(method(HttpMethod.POST))
                .andExpect(content().formData(form))
                .andRespond(withSuccess("{\"access_token\":\"kakao-access\",\"token_type\":\"bearer\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(client.fetchAccessToken("code-1")).isEqualTo("kakao-access");
        server.verify();
    }

    @Test
    void 회원_번호와_닉네임과_프로필_사진만_읽는다() {
        server.expect(requestTo(USER_INFO_URI)).andExpect(header("Authorization", "Bearer kakao-access"))
                .andRespond(withSuccess("""
                        {"id": 1001, "connected_at": "2026-01-01T00:00:00Z",
                         "kakao_account": {"email": "someone@example.com", "gender": "male",
                           "profile": {"nickname": "민수", "profile_image_url": "https://img.example.test/1.jpg",
                                       "thumbnail_image_url": "https://img.example.test/1s.jpg"}}}
                        """, MediaType.APPLICATION_JSON));

        KakaoUserInfoResponseDto info = client.fetchUserInfo("kakao-access");

        assertThat(info.id()).isEqualTo(1001L);
        assertThat(info.nickname()).isEqualTo("민수");
        assertThat(info.profileImageUrl()).isEqualTo("https://img.example.test/1.jpg");
    }

    @Test
    void 프로필에_동의하지_않아도_읽힌다() {
        server.expect(requestTo(USER_INFO_URI))
                .andRespond(withSuccess("{\"id\": 1002}", MediaType.APPLICATION_JSON));

        KakaoUserInfoResponseDto info = client.fetchUserInfo("kakao-access");

        assertThat(info.id()).isEqualTo(1002L);
        assertThat(info.nickname()).isNull();
        assertThat(info.profileImageUrl()).isNull();
    }

    @Test
    void 카카오가_거절하면_KakaoAuthException() {
        server.expect(requestTo(TOKEN_URI)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> client.fetchAccessToken("bad")).isInstanceOf(KakaoAuthException.class);
    }

    @Test
    void 토큰_응답이_비면_KakaoAuthException() {
        server.expect(requestTo(TOKEN_URI)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.fetchAccessToken("code-1")).isInstanceOf(KakaoAuthException.class);
    }

    @Test
    void 연결_끊기는_관리자_키와_회원_번호로_부른다() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("target_id_type", "user_id");
        form.add("target_id", "12345");
        server.expect(requestTo(UNLINK_URI)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "KakaoAK test-admin-key"))
                .andExpect(content().formData(form))
                .andRespond(withSuccess("{\"id\": 12345}", MediaType.APPLICATION_JSON));

        client.unlink("12345");

        server.verify();
    }

    @Test
    void 연결_끊기를_카카오가_거절하면_KakaoAuthException() {
        server.expect(requestTo(UNLINK_URI)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.unlink("12345")).isInstanceOf(KakaoAuthException.class);
    }
}
