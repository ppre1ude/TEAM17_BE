package com.starterpack;

import static org.assertj.core.api.Assertions.assertThat;

import com.starterpack.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 화면에 여는 API 는 설계 문서(renewal-design-backend.md) 8.1 의 표에 있는 것이 전부다. */
class ApiSurfaceTest extends IntegrationTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    // /api 아래에 등록된 주소를 "GET /api/..." 글자로 모은다.
    private List<String> apiMappings() {
        return handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPatternValues().stream()
                        .flatMap(pattern -> info.getMethodsCondition().getMethods().stream()
                                .map(method -> method + " " + pattern)))
                .filter(mapping -> mapping.contains(" /api/"))
                .toList();
    }

    @Test
    void API는_설계_8_1의_표와_정확히_같다() {
        assertThat(apiMappings()).containsExactlyInAnyOrder(
                "GET /api/auth/csrf-token", "POST /api/auth/signup", "POST /api/auth/login", "POST /api/auth/demo",
                "POST /api/auth/logout", "POST /api/auth/refresh", "GET /api/auth/me", "PATCH /api/auth/me", "DELETE /api/auth/me",
                "GET /api/auth/kakao/callback", "GET /api/members/{userId}",
                "GET /api/starterPack/packs", "GET /api/starterPack/categories/{categoryId}/packs",
                "GET /api/starterPack/packs/{id}", "POST /api/starterPack/packs", "PATCH /api/starterPack/packs/{id}",
                "DELETE /api/starterPack/packs/{id}", "POST /api/starterPack/packs/{id}/like",
                "POST /api/starterPack/packs/{id}/bookmark",
                "GET /api/starterPack/{packId}/comments", "POST /api/starterPack/{packId}/comments",
                "PUT /api/starterPack/comments/{commentId}", "DELETE /api/starterPack/comments/{commentId}",
                "POST /api/starterPack/comments/{commentId}/like",
                "GET /api/feeds", "POST /api/feeds", "PATCH /api/feeds/{feedId}", "DELETE /api/feeds/{feedId}",
                "POST /api/feeds/{feedId}/like",
                "POST /api/s3/presigned-urls", "GET /api/files/{dir}/{name}");
    }

    @Test
    void prod_프로필에서_Swagger_주소가_닫혀_있다() throws Exception {
        PropertySource<?> prod = new YamlPropertySourceLoader()
                .load("prod", new ClassPathResource("application-prod.yml")).get(0);

        assertThat(prod.getProperty("springdoc.api-docs.enabled")).isEqualTo(false);
        assertThat(prod.getProperty("springdoc.swagger-ui.enabled")).isEqualTo(false);
    }
}
