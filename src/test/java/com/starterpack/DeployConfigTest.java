package com.starterpack;

import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;

/** 배포 점검표(docs/renewal-plan-deploy.md)의 순서대로 설정값을 넣어도 서버가 뜬다. */
class DeployConfigTest {

    /** 점검표 2단계에서 넣는 이름. 카카오 값은 5단계에서 넣고, STORAGE_PATH_STYLE 은 보통 넣지 않는다. */
    private static final String[] STEP_2 = {"SPRING_PROFILES_ACTIVE", "DB_URL", "DB_USERNAME", "DB_PASSWORD",
            "JWT_SECRET", "STORAGE_ENDPOINT", "STORAGE_REGION", "STORAGE_BUCKET", "STORAGE_ACCESS_KEY",
            "STORAGE_SECRET_KEY", "FRONTEND_URL", "ADMIN_EMAIL", "ADMIN_PASSWORD"};

    @Test
    void 카카오_값을_넣기_전에도_application_yml의_값이_모두_풀린다() throws Exception {
        Map<String, Object> railway = new HashMap<>();
        for (String name : STEP_2) {
            railway.put(name, "x");
        }
        MutablePropertySources sources = new MutablePropertySources();
        sources.addLast(new MapPropertySource("railway", railway));
        PropertySource<?> yml = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).get(0);
        sources.addLast(yml);
        PropertySourcesPropertyResolver resolver = new PropertySourcesPropertyResolver(sources);

        for (String name : ((EnumerablePropertySource<?>) yml).getPropertyNames()) {
            assertThatCode(() -> resolver.getProperty(name)).as(name).doesNotThrowAnyException();
        }
    }
}
