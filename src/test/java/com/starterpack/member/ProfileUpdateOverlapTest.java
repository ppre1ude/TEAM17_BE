package com.starterpack.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willAnswer;

import com.starterpack.member.entity.Member;
import com.starterpack.member.repository.MemberRepository;
import com.starterpack.member.service.MemberService;
import com.starterpack.support.IntegrationTest;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

/**
 * 같은 회원의 프로필 저장과 탈퇴가 겹쳐도 탈퇴가 남는다.
 *
 * <p>다른 통합 테스트와 달리 트랜잭션 밖에서 돌아서 실제로 커밋한다. 두 요청을 스레드 둘로 겹친다
 * (저장이 회원을 읽음 → 탈퇴 → 저장이 커밋). 만든 회원은 끝나고 지운다.
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ProfileUpdateOverlapTest extends IntegrationTest {

    @Autowired MemberService memberService;
    @Autowired MemberRepository memberRepository;
    @Autowired JdbcTemplate jdbc;

    private Member member;

    @BeforeEach
    void setUp() {
        member = fx.member("겹치는회원");
        member.setProfileImageUrl("/api/files/profile/" + member.getUserId() + "-" + UUID.randomUUID() + ".jpg");
        memberRepository.save(member);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from member where user_id = ?", member.getUserId());
    }

    @Test
    void 프로필을_저장하는_사이에_한_탈퇴가_되살아나지_않는다() throws Exception {
        Long id = member.getUserId();
        CountDownLatch saveHasLoaded = new CountDownLatch(1);
        CountDownLatch letSaveFinish = new CountDownLatch(1);
        AtomicBoolean firstDelete = new AtomicBoolean(true);
        // 저장은 회원을 읽고 값을 바꾼 뒤 전 사진을 지우는 데서 멈춘다(트랜잭션은 열려 있다). 탈퇴의 삭제는 멈추지 않는다.
        willAnswer(call -> {
            if (firstDelete.getAndSet(false)) {
                saveHasLoaded.countDown();
                letSaveFinish.await(10, TimeUnit.SECONDS);
            }
            return null;
        }).given(s3).deleteObject(any(DeleteObjectRequest.class));

        ExecutorService requests = Executors.newFixedThreadPool(2);
        try {
            Future<?> save = requests.submit(() -> memberService.updateProfile(id, "바꾼닉네임", "소개", ""));
            assertThat(saveHasLoaded.await(10, TimeUnit.SECONDS)).isTrue();
            Future<?> withdraw = requests.submit(() -> memberService.withdraw(id));
            try {
                withdraw.get(1, TimeUnit.SECONDS);
            } catch (TimeoutException waitingForSave) {
                // 저장이 그 회원의 줄을 잠그고 있으면 탈퇴는 저장이 끝나기를 기다린다.
            }
            letSaveFinish.countDown();
            save.get(10, TimeUnit.SECONDS);
            withdraw.get(10, TimeUnit.SECONDS);
        } finally {
            letSaveFinish.countDown();
            requests.shutdownNow();
        }

        assertThat(jdbc.queryForObject("""
                select count(*) from member
                where user_id = ? and withdrawn_at is not null and is_active = false
                  and email is null and bio is null and nickname like 'withdrawn-%'
                """, Integer.class, id)).isOne();
    }
}
