package com.starterpack.support;

import com.starterpack.auth.kakao.KakaoApiClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * MySQL(Testcontainers) 위에서 애플리케이션 전체를 띄우는 테스트의 바탕. 테스트가 끝나면 되돌린다.
 *
 * <p>/api 요청에 spring-security-test 의 {@code .with(csrf())} 를 쓰지 않는다. 그 도구는 공유하는 컨텍스트의
 * CSRF 저장소를 세션 방식으로 바꿔 놓아서, 뒤에 도는 테스트의 쿠키·헤더 방식 CSRF 가 모두 403 이 된다.
 * 프론트엔드처럼 XSRF-TOKEN 쿠키와 X-XSRF-TOKEN 헤더에 같은 값을 싣는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import({TestcontainersConfig.class, Fixtures.class})
public abstract class IntegrationTest {

    static {
        // 운영에서는 main 클래스가 가장 먼저 초기화되어 시간대를 한국 시간으로 정한다.
        // 테스트도 컨텍스트(Hibernate 의 시계, DB 연결)가 뜨기 전에 그렇게 한다.
        try {
            Class.forName("com.starterpack.StarterPackApplication");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected Fixtures fx;

    /** 테스트는 카카오에 요청하지 않는다. 모든 테스트가 같은 컨텍스트를 쓰도록 여기서 바꿔 둔다. */
    @MockitoBean
    protected KakaoApiClient kakao;

    /** 테스트는 사진 저장소에 요청하지 않는다. 올릴 주소·보기 주소의 서명은 네트워크 없이 계산되므로 진짜를 쓴다. */
    @MockitoBean
    protected S3Client s3;
}
