package com.starterpack;

import static org.assertj.core.api.Assertions.assertThat;

import com.starterpack.feed.entity.Feed;
import com.starterpack.feed.repository.FeedRepository;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackComment;
import com.starterpack.pack.repository.PackCommentRepository;
import com.starterpack.pack.repository.PackRepository;
import com.starterpack.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 글을 고치는 요청과 좋아요·후기 요청이 겹쳐도 세는 칸이 남는다.
 *
 * <p>다른 통합 테스트와 달리 트랜잭션 밖에서 돌아서 실제로 커밋한다. 요청 두 개가 겹치는 순서
 * (고치는 쪽이 읽음 → 세는 쪽이 커밋 → 고치는 쪽이 커밋)를 그대로 만든다. 만든 줄은 끝나고 지운다.
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CounterOverlapTest extends IntegrationTest {

    @Autowired PlatformTransactionManager txManager;
    @Autowired JdbcTemplate jdbc;
    @Autowired PackRepository packRepository;
    @Autowired PackCommentRepository packCommentRepository;
    @Autowired FeedRepository feedRepository;

    private Member owner;
    private Pack pack;

    @BeforeEach
    void setUp() {
        owner = fx.member("글쓴이");
        pack = fx.pack(owner);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from feed where pack_id = ?", pack.getId());
        jdbc.update("delete from pack where id = ?", pack.getId()); // 품목·댓글은 같이 지워진다
        jdbc.update("delete from category where id = ?", pack.getCategory().getId());
        jdbc.update("delete from member where user_id = ?", owner.getUserId());
    }

    /** edit 이 글을 읽은 뒤, 다른 요청(count)이 먼저 커밋하고, 그다음 edit 이 커밋한다. */
    private void overlap(Runnable loadAndEdit, Runnable count) {
        TransactionTemplate other = new TransactionTemplate(txManager);
        other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            loadAndEdit.run();
            other.executeWithoutResult(inner -> count.run());
        });
    }

    private int count(String table, String column, Long id) {
        return jdbc.queryForObject("select " + column + " from " + table + " where id = ?", Integer.class, id);
    }

    @Test
    void 팩을_고치는_동안_늘어난_좋아요_저장_후기_수가_남는다() {
        Long id = pack.getId();

        overlap(() -> packRepository.findActiveById(id).orElseThrow().setName("고친 이름"), () -> {
            packRepository.incrementLikeCount(id);
            packRepository.incrementPackBookmarkCount(id);
            packRepository.incrementReviewCount(id);
        });

        assertThat(jdbc.queryForObject("select name from pack where id = ?", String.class, id)).isEqualTo("고친 이름");
        assertThat(count("pack", "like_count", id)).isEqualTo(1);
        assertThat(count("pack", "bookmark_count", id)).isEqualTo(1);
        assertThat(count("pack", "review_count", id)).isEqualTo(1);
    }

    @Test
    void 후기를_고치는_동안_늘어난_좋아요_수가_남는다() {
        Feed review = fx.review(owner, pack);
        Long id = review.getId();

        overlap(() -> feedRepository.findById(id).orElseThrow().update("고친 후기", null),
                () -> feedRepository.incrementLikeCount(id));

        assertThat(count("feed", "like_count", id)).isEqualTo(1);
    }

    @Test
    void 댓글을_고치는_동안_늘어난_좋아요_수가_남는다() {
        PackComment comment = fx.comment(owner, pack);
        Long id = comment.getId();

        overlap(() -> packCommentRepository.findById(id).orElseThrow().updateContent("고친 댓글"),
                () -> packCommentRepository.incrementLikeCount(id));

        assertThat(count("pack_comment", "like_count", id)).isEqualTo(1);
    }
}
