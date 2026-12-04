package com.starterpack.auth.kakao;

import com.starterpack.auth.dto.KakaoTokenResponseDto;
import com.starterpack.auth.dto.KakaoUserInfoResponseDto;
import com.starterpack.exception.KakaoAuthException;
import com.starterpack.exception.KakaoServerException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/** 카카오에 인가 코드로 토큰을 받고, 토큰으로 회원 정보를 받고, 탈퇴 때 연결을 끊는다. */
@Component
public class KakaoApiClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private final RestClient restClient;
    private final String clientId;
    private final String clientSecret;
    private final String adminKey;
    private final String redirectUri;
    private final String tokenUri;
    private final String userInfoUri;
    private final String unlinkUri;

    @Autowired
    public KakaoApiClient(
            @Value("${kakao.client-id}") String clientId,
            @Value("${kakao.client-secret}") String clientSecret,
            @Value("${kakao.admin-key}") String adminKey,
            @Value("${kakao.redirect-uri}") String redirectUri,
            @Value("${kakao.token-uri}") String tokenUri,
            @Value("${kakao.user-info-uri}") String userInfoUri,
            @Value("${kakao.unlink-uri}") String unlinkUri
    ) {
        this(RestClient.builder().requestFactory(timeoutFactory()),
                clientId, clientSecret, adminKey, redirectUri, tokenUri, userInfoUri, unlinkUri);
    }

    /** 테스트가 가짜 서버를 물린 builder 를 넘길 수 있게 열어 둔다. */
    public KakaoApiClient(RestClient.Builder builder, String clientId, String clientSecret, String adminKey,
            String redirectUri, String tokenUri, String userInfoUri, String unlinkUri) {
        this.restClient = builder.build();
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.adminKey = adminKey;
        this.redirectUri = redirectUri;
        this.tokenUri = tokenUri;
        this.userInfoUri = userInfoUri;
        this.unlinkUri = unlinkUri;
    }

    private static SimpleClientHttpRequestFactory timeoutFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(READ_TIMEOUT);
        return factory;
    }

    /** 인가 코드로 카카오 액세스 토큰을 받는다. */
    public String fetchAccessToken(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("code", code);

        KakaoTokenResponseDto token = exchange(restClient.post().uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form), KakaoTokenResponseDto.class);
        if (token == null || token.accessToken() == null) {
            throw new KakaoAuthException("카카오 토큰 발급 실패: 응답에 토큰이 없음");
        }
        return token.accessToken();
    }

    /** 카카오 액세스 토큰으로 회원 정보를 받는다. */
    public KakaoUserInfoResponseDto fetchUserInfo(String accessToken) {
        KakaoUserInfoResponseDto userInfo = exchange(restClient.get().uri(userInfoUri)
                .header("Authorization", "Bearer " + accessToken), KakaoUserInfoResponseDto.class);
        if (userInfo == null || userInfo.id() == null) {
            throw new KakaoAuthException("카카오 회원 정보 조회 실패: 응답에 회원 번호가 없음");
        }
        return userInfo;
    }

    /** 회원 탈퇴 때 카카오 쪽 연결을 끊는다. 관리자 키로 카카오 회원 번호를 지정한다. */
    public void unlink(String providerId) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("target_id_type", "user_id");
        form.add("target_id", providerId);

        exchange(restClient.post().uri(unlinkUri)
                .header("Authorization", "KakaoAK " + adminKey)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form), String.class);
    }

    private <T> T exchange(RestClient.RequestHeadersSpec<?> request, Class<T> type) {
        try {
            return request.retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                        throw new KakaoAuthException("카카오 요청 실패 - 응답 코드: " + res.getStatusCode());
                    })
                    .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                        throw new KakaoServerException("카카오 서버 오류 - 응답 코드: " + res.getStatusCode());
                    })
                    .body(type);
        } catch (ResourceAccessException e) {
            throw new KakaoServerException("카카오 서버 연결 실패 (타임아웃 또는 네트워크 오류)");
        }
    }
}
