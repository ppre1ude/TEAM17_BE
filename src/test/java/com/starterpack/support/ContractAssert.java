package com.starterpack.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import org.springframework.test.web.servlet.ResultActions;

public final class ContractAssert {

    private ContractAssert() {}

    /** 응답의 그 위치에 있는 객체가 정확히 이 칸들만 가진다. */
    public static void hasExactKeys(ResultActions result, String jsonPath, String... keys) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        Map<String, Object> object = JsonPath.read(body, jsonPath);
        assertThat(object.keySet()).containsExactlyInAnyOrder(keys);
    }
}
