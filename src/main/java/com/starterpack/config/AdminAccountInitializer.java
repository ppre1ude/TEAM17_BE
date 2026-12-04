package com.starterpack.config;

import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 서버가 뜰 때 운영 계정(처음 데이터의 회원 1번)의 이메일과 비밀번호를 설정값으로 맞춘다.
 * 그 값은 저장소에 두지 않으려고 처음 데이터(V2__seed.sql)에는 비워 둔다.
 */
@Slf4j
@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private static final long ADMIN_ID = 1L;
    private static final int BCRYPT_MAX_BYTES = 72;
    private static final int EMAIL_MAX_LENGTH = 100;

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminAccountInitializer(MemberRepository memberRepository, PasswordEncoder passwordEncoder,
            @Value("${admin.email:}") String email, @Value("${admin.password:}") String password) {
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            log.warn("ADMIN_EMAIL, ADMIN_PASSWORD 가 없어 운영 계정을 바꾸지 않았습니다. 앞에서 넣은 값이 있으면 그대로 남습니다.");
            return;
        }
        // 아래 둘은 저장하다 예외가 나서 서버가 내려간다. 미리 막고 서버는 띄운다.
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            log.error("ADMIN_PASSWORD 가 72바이트를 넘어 운영 계정을 바꾸지 않았습니다.");
            return;
        }
        if (email.length() > EMAIL_MAX_LENGTH) {
            log.error("ADMIN_EMAIL 이 100자를 넘어 운영 계정을 바꾸지 않았습니다.");
            return;
        }
        // 이메일은 유일해야 한다. 여기서 막지 않으면 서버가 뜨지 못한다.
        if (memberRepository.findByEmail(email).filter(m -> m.getUserId() != ADMIN_ID).isPresent()) {
            log.error("ADMIN_EMAIL 을 다른 회원이 쓰고 있어 운영 계정을 바꾸지 않았습니다.");
            return;
        }
        Member admin = memberRepository.findById(ADMIN_ID).orElse(null);
        if (admin == null) {
            log.error("운영 계정(회원 1번)이 없어 이메일과 비밀번호를 넣지 못했습니다.");
            return;
        }
        admin.setEmail(email);
        if (admin.getPassword() == null || !passwordEncoder.matches(password, admin.getPassword())) {
            admin.setPassword(passwordEncoder.encode(password));
        }
    }
}
