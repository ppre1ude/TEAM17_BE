package com.starterpack.member.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/** 회원. 서비스가 쓰는 것만 갖는다: 이메일, 비밀번호, 닉네임, 가입 방법, 프로필 사진. */
@Entity
@Getter
@Setter
@Table(name = "member")
public class Member {

    /** 탈퇴한 회원의 닉네임 칸은 이 뒤에 회원 번호를 붙인 값이다. 가입 닉네임 규칙(한글·영문·숫자)으로는 만들 수 없다. */
    public static final String WITHDRAWN_NICKNAME_PREFIX = "withdrawn-";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long userId;

    /** 카카오·데모 회원은 이메일이 없다(NULL). */
    @Column(unique = true, length = 100)
    private String email;

    /** 이메일로 가입한 회원만 갖는다. */
    @Column(length = 255)
    private String password;

    @Column(nullable = false, unique = true, length = 50)
    private String nickname;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 20)
    private Provider provider;

    @Column(name = "provider_id", length = 100)
    private String providerId;

    @Column(name = "profile_image_url", length = 500)
    private String profileImageUrl;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    /** 탈퇴한 때. 관리자가 비활성화한 회원과 가린다(그쪽은 NULL). */
    @Column(name = "withdrawn_at")
    private LocalDateTime withdrawnAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Member() {}

    public Member(String email, String password, String nickname, Provider provider, String providerId) {
        this.email = email;
        this.password = password;
        this.nickname = nickname;
        this.provider = provider;
        this.providerId = providerId;
        this.isActive = true;
    }

    public static Member createUser(String email, String password, String nickname, Provider provider,
            String providerId) {
        Member member = new Member(email, password, nickname, provider, providerId);
        member.setRole(Role.USER);
        return member;
    }

    /** 탈퇴: 비활성으로 두고 사람을 알아볼 칸을 지운다. 글은 남는다. */
    public void withdraw() {
        this.isActive = false;
        this.withdrawnAt = LocalDateTime.now();
        this.email = null;
        this.password = null;
        this.providerId = null;
        this.profileImageUrl = null;
        this.nickname = WITHDRAWN_NICKNAME_PREFIX + userId;
    }

    public boolean isWithdrawn() {
        return withdrawnAt != null;
    }

    /** 글의 작성자 이름. 응답은 닉네임 대신 이것을 쓴다. */
    public String displayName() {
        return isWithdrawn() ? "탈퇴한 회원" : nickname;
    }

    /** 글의 작성자 프로필 사진. 탈퇴했거나 없으면 빈 값이다. */
    public String displayProfileImageUrl() {
        return isWithdrawn() || profileImageUrl == null ? "" : profileImageUrl;
    }

    public enum Provider {
        EMAIL, KAKAO, DEMO
    }
}
