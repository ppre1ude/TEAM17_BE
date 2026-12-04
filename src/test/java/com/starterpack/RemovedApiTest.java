package com.starterpack;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest
@ActiveProfiles("test")
class RemovedApiTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    // 등록된 주소를 "GET /api/..." 글자로 모은다.
    private List<String> mappings() {
        return handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPatternValues().stream()
                        .flatMap(pattern -> info.getMethodsCondition().getMethods().stream()
                                .map(method -> method + " " + pattern)))
                .toList();
    }

    @Test
    void 지운_API는_등록되어_있지_않다() {
        assertThat(mappings()).noneMatch(m ->
                m.contains(" /api/products") || m.contains(" /api/link-policies")
                || m.contains(" /api/members") || m.contains(" /api/categories")
                || m.endsWith(" /api/starterPack/packs/recommendations")
                || m.endsWith(" /api/starterPack/packs/{id}/likes")
                || m.equals("GET /api/feeds/{feedId}")
                || m.contains("/api/feeds/{feedId}/likes") || m.contains("/api/feeds/{feedId}/comments")
                || m.contains(" /api/feeds/comments") || m.contains("/api/feeds/{feedId}/bookmark")
                || m.contains(" /admin/products") || m.contains(" /admin/link-policies"));
    }
}
