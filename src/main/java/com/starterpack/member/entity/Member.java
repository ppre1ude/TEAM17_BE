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
import java.util.UUID;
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

    /** 가입할 때와 닉네임을 바꿀 때의 규칙. */
    public static final String NICKNAME_RULE = "^[가-힣a-zA-Z0-9]{2,20}$";
    public static final String NICKNAME_MESSAGE = "닉네임은 한글, 영문, 숫자 2~20자여야 합니다";

    /** 탈퇴한 회원의 글에 보이는 이름. 화면이 이 이름으로 탈퇴한 회원을 가리므로 진짜 닉네임으로 내주지 않는다. */
    public static final String WITHDRAWN_NAME = "탈퇴한 회원";
    /** 데모 계정의 처음 닉네임. 데모 계정을 되돌릴 때 이 이름으로 돌아가므로 남에게 내주지 않는다. */
    public static final String DEMO_NICKNAME = "데모 계정";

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

    /** 한 줄 소개. 없으면 NULL 이다. */
    @Column(length = 50)
    private String bio;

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
        this.bio = null;
        // 미리 알 수 있는 값이면 누가 그 닉네임을 먼저 차지해 탈퇴를 막을 수 있다(유일 제약). 46자.
        this.nickname = "withdrawn-" + UUID.randomUUID();
    }

    public boolean isWithdrawn() {
        return withdrawnAt != null;
    }

    /** 글의 작성자 이름. 응답은 닉네임 대신 이것을 쓴다. */
    public String displayName() {
        return isWithdrawn() ? WITHDRAWN_NAME : nickname;
    }

    /** 글의 작성자 프로필 사진. 탈퇴했거나 없으면 빈 값이다. */
    public String displayProfileImageUrl() {
        return isWithdrawn() || profileImageUrl == null ? "" : profileImageUrl;
    }

    public enum Provider {
        EMAIL, KAKAO, DEMO
    }
}
