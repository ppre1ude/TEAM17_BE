package com.starterpack.config;

import com.starterpack.auth.exception.CustomAccessDeniedHandler;
import com.starterpack.auth.exception.CustomAuthenticationEntryPoint;
import com.starterpack.auth.jwt.JwtTokenFilter;
import com.starterpack.auth.jwt.JwtTokenResolver;
import com.starterpack.auth.jwt.JwtTokenUtil;
import com.starterpack.auth.service.MemberDetailsServiceImpl;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.security.servlet.PathRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtTokenUtil jwtTokenUtil;
    private final MemberDetailsServiceImpl memberDetailsService;
    private final CustomAuthenticationEntryPoint customAuthenticationEntryPoint;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;
    private final JwtTokenResolver jwtTokenResolver;

    /** 로그인도 CSRF 검사도 필요 없는 주소. 공개 경로는 이 파일의 목록에만 둔다. */
    private static final String[] AUTH_ENTRY_URLS = {
            "/api/auth/signup",
            "/api/auth/login",
            "/api/auth/demo",
            "/api/auth/refresh",
            "/api/auth/kakao/callback",
            "/api/auth/csrf-token"
    };

    /** 로그인 없이 볼 수 있는 조회 주소. */
    private static final String[] PUBLIC_GET_URLS = {
            "/api/starterPack/packs",
            "/api/starterPack/packs/*",
            "/api/starterPack/categories/*/packs",
            "/api/starterPack/*/comments",
            "/api/feeds",
            "/api/files/**"
    };

    @Bean
    public WebSecurityCustomizer webSecurityCustomizer() {
        return (web) -> web.ignoring()
                .requestMatchers(PathRequest.toStaticResources().atCommonLocations())
                .requestMatchers("/favicon.ico", "/.well-known/**");
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository(@Value("${app.cookie.secure}") boolean cookieSecure) {
        PlainTextCookieCsrfTokenRepository repository = new PlainTextCookieCsrfTokenRepository();
        repository.setCookieName("XSRF-TOKEN");
        repository.setHeaderName("X-XSRF-TOKEN");
        repository.setSecure(cookieSecure);
        repository.setCookiePath("/");
        repository.setSameSite("Lax");
        return repository;
    }

    @Bean
    public CsrfTokenRequestHandler csrfTokenRequestHandler() {
        CsrfTokenRequestAttributeHandler handler = new CsrfTokenRequestAttributeHandler();
        handler.setCsrfRequestAttributeName("_csrf");
        return handler;
    }

    @Bean
    @Order(1)
    public SecurityFilterChain apiFilterChain(HttpSecurity http, CsrfTokenRepository csrfTokenRepository) throws Exception {
        http
                .securityMatcher("/api/**")
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)) // 세션 STATELESS
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(csrfTokenRequestHandler())
                        .ignoringRequestMatchers(AUTH_ENTRY_URLS)
                )
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(AUTH_ENTRY_URLS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET_URLS).permitAll()
                        // 로그아웃은 로그인 없이도 부를 수 있지만 CSRF 검사는 받는다.
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout").permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(
                        new JwtTokenFilter(memberDetailsService, jwtTokenUtil,
                                List.of(AUTH_ENTRY_URLS),
                                jwtTokenResolver),
                        UsernamePasswordAuthenticationFilter.class
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(customAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler)
                );
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain adminFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/admin/**")
                .csrf(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/admin/login").permitAll()
                        .anyRequest().hasRole("ADMIN")
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .addFilterBefore(
                new JwtTokenFilter(memberDetailsService, jwtTokenUtil, List.of(), jwtTokenResolver),
                UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(customAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler)
                );
        return http.build();
    }


}
