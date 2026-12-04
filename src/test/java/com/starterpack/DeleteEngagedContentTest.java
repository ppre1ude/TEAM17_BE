package com.starterpack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.starterpack.feed.entity.Feed;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackComment;
import com.starterpack.pack.repository.PackCommentRepository;
import com.starterpack.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 좋아요·저장·댓글이 달린 글도 지워진다. */
class DeleteEngagedContentTest extends IntegrationTest {

    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired PackCommentRepository packCommentRepository;

    private MockHttpServletRequestBuilder as(Member member, MockHttpServletRequestBuilder request) {
        return request.cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private int rows(String table, String column, Long id) {
        return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Integer.class, id);
    }

    /** 실제 요청처럼, 지우는 요청이 앞 요청에서 만든 좋아요·댓글 객체를 들고 있지 않게 한다. */
    private void detach() {
        em.flush();
        em.clear();
    }

    @Test
    void 좋아요_저장_댓글이_달린_팩을_작성자가_지운다() throws Exception {
        Member owner = fx.member("글쓴이");
        Member reader = fx.member("읽는이");
        Pack pack = fx.pack(owner);
        mvc.perform(as(reader, post("/api/starterPack/packs/{id}/like", pack.getId()))).andExpect(status().isOk());
        mvc.perform(as(reader, post("/api/starterPack/packs/{id}/bookmark", pack.getId()))).andExpect(status().isOk());
        PackComment root = fx.comment(reader, pack);
        packCommentRepository.save(PackComment.createReply(pack, owner, "답글", root));
        detach();

        mvc.perform(as(owner, delete("/api/starterPack/packs/{id}", pack.getId()))).andExpect(status().isNoContent());
        em.flush();

        assertThat(rows("pack", "id", pack.getId())).isZero();
        assertThat(rows("pack_like", "pack_id", pack.getId())).isZero();
        assertThat(rows("pack_bookmark", "pack_id", pack.getId())).isZero();
        assertThat(rows("pack_comment", "pack_id", pack.getId())).isZero();
    }

    @Test
    void 좋아요가_달린_후기를_작성자가_지운다() throws Exception {
        Member writer = fx.member("글쓴이");
        Member reader = fx.member("읽는이");
        Feed review = fx.review(writer, fx.pack(writer));
        mvc.perform(as(reader, post("/api/feeds/{id}/like", review.getId()))).andExpect(status().isOk());
        detach();

        mvc.perform(as(writer, delete("/api/feeds/{id}", review.getId()))).andExpect(status().isNoContent());
        em.flush();

        assertThat(rows("feed", "id", review.getId())).isZero();
        assertThat(rows("feed_like", "feed_id", review.getId())).isZero();
    }
}
