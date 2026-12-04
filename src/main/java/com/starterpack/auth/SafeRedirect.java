package com.starterpack.auth;

/** 로그인 뒤 돌아갈 곳. 우리 화면 안의 경로만 받는다. */
public final class SafeRedirect {

    private SafeRedirect() {}

    /**
     * "/" 로 시작하고, 둘째 글자가 "/" 나 "\" 가 아니고(브라우저는 둘 다 다른 사이트로 읽는다),
     * 제어 문자가 없으면 그대로 돌려준다. 아니면 "/" 다.
     */
    public static String path(String state) {
        if (state == null || !state.startsWith("/")) {
            return "/";
        }
        if (state.length() > 1 && (state.charAt(1) == '/' || state.charAt(1) == '\\')) {
            return "/";
        }
        if (state.chars().anyMatch(Character::isISOControl)) {
            return "/";
        }
        return state;
    }
}
