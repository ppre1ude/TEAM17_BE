package com.starterpack.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SafeRedirectTest {

    @ParameterizedTest
    @ValueSource(strings = {"/", "/starterpack/3", "/mypage?tab=mine"})
    void 경로는_그대로(String state) {
        assertThat(SafeRedirect.path(state)).isEqualTo(state);
    }

    @ParameterizedTest
    @ValueSource(strings = {"//evil.com", "/\\evil.com", "https://evil.com", "evil", "", "/\t/evil.com", "/a\nb"})
    void 나머지는_루트(String state) {
        assertThat(SafeRedirect.path(state)).isEqualTo("/");
    }

    @Test
    void null도_루트() {
        assertThat(SafeRedirect.path(null)).isEqualTo("/");
    }
}
