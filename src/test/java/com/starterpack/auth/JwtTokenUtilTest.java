package com.starterpack.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.member.entity.Role;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class JwtTokenUtilTest {

    private static final String KEY = randomKey();

    private static String randomKey() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static JwtTokenUtil util(String key, long accessMs, long refreshMs) {
        JwtTokenUtil util = new JwtTokenUtil(key, accessMs, refreshMs);
        util.init();
        return util;
    }

    private final JwtTokenUtil jwt = util(KEY, 1_800_000, 1_209_600_000);

    @Test
    void 액세스_토큰에서_회원_번호를_읽는다() {
        assertThat(jwt.parseAccess(jwt.createAccessToken(7L, Role.USER))).contains(7L);
    }

    @Test
    void 리프레시_토큰에서_회원_번호를_읽는다() {
        assertThat(jwt.parseRefresh(jwt.createRefreshToken(7L))).contains(7L);
    }

    @Test
    void 리프레시_토큰은_액세스로_읽히지_않는다() {
        assertThat(jwt.parseAccess(jwt.createRefreshToken(1L))).isEmpty();
    }

    @Test
    void 액세스_토큰은_리프레시로_읽히지_않는다() {
        assertThat(jwt.parseRefresh(jwt.createAccessToken(1L, Role.USER))).isEmpty();
    }

    @Test
    void 만료된_토큰은_빈_값이다() {
        JwtTokenUtil expired = util(KEY, -1_000, -1_000);

        assertThat(jwt.parseAccess(expired.createAccessToken(1L, Role.USER))).isEmpty();
        assertThat(jwt.parseRefresh(expired.createRefreshToken(1L))).isEmpty();
    }

    @Test
    void 다른_키로_만든_토큰과_토큰이_아닌_글자는_빈_값이다() {
        JwtTokenUtil other = util(randomKey(), 1_800_000, 1_209_600_000);

        assertThat(jwt.parseAccess(other.createAccessToken(1L, Role.USER))).isEmpty();
        assertThat(jwt.parseAccess("not-a-token")).isEmpty();
        assertThat(jwt.parseAccess("")).isEmpty();
    }
}
