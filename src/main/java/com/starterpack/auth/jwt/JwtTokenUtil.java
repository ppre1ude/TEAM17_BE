package com.starterpack.auth.jwt;

import com.starterpack.member.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import java.security.Key;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 액세스·리프레시 토큰을 만들고 읽는다.
 * 토큰의 주체는 회원 번호다(카카오 회원은 이메일이 없을 수 있다).
 * 토큰에 종류(typ)를 담아, 리프레시 토큰이 액세스 토큰 자리에서 통하지 않게 한다.
 */
@Component
public class JwtTokenUtil {

    private static final String TYPE_CLAIM = "typ";
    private static final String ACCESS = "access";
    private static final String REFRESH = "refresh";

    private final String secretKeyString;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;
    private Key signingKey;

    public JwtTokenUtil(
            @Value("${jwt.secret-key}") String secretKeyString,
            @Value("${jwt.access-expiration-ms}") long accessExpirationMs,
            @Value("${jwt.refresh-expiration-ms}") long refreshExpirationMs
    ) {
        this.secretKeyString = secretKeyString;
        this.accessExpirationMs = accessExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    /** Base64 로 적힌 키를 서명 키로 바꾼다. */
    @PostConstruct
    public void init() {
        this.signingKey = Keys.hmacShaKeyFor(Base64.getDecoder().decode(secretKeyString));
    }

    public String createAccessToken(Long memberId, Role role) {
        Claims claims = Jwts.claims();
        claims.put(TYPE_CLAIM, ACCESS);
        claims.put("role", role.getKey());
        return sign(claims, memberId, accessExpirationMs);
    }

    public String createRefreshToken(Long memberId) {
        Claims claims = Jwts.claims();
        claims.put(TYPE_CLAIM, REFRESH);
        return sign(claims, memberId, refreshExpirationMs);
    }

    /** 유효한 액세스 토큰이면 회원 번호. 종류가 다르거나 만료·위조면 빈 값. */
    public Optional<Long> parseAccess(String token) {
        return parse(token, ACCESS);
    }

    /** 유효한 리프레시 토큰이면 회원 번호. 종류가 다르거나 만료·위조면 빈 값. */
    public Optional<Long> parseRefresh(String token) {
        return parse(token, REFRESH);
    }

    private String sign(Claims claims, Long memberId, long expirationMs) {
        Date now = new Date();
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(String.valueOf(memberId))
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + expirationMs))
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    private Optional<Long> parse(String token, String type) {
        try {
            // 서명이 틀리거나 만료됐으면 여기서 예외가 난다.
            Claims claims = Jwts.parserBuilder().setSigningKey(signingKey).build()
                    .parseClaimsJws(token).getBody();
            if (!type.equals(claims.get(TYPE_CLAIM, String.class))) {
                return Optional.empty();
            }
            return Optional.of(Long.valueOf(claims.getSubject()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
