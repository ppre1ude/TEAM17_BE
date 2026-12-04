package com.starterpack.pack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackComment;
import com.starterpack.pack.service.PackCommentService;
import com.starterpack.support.ContractAssert;
import com.starterpack.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 댓글 API 가 화면과 맺은 계약(응답 모양, 좋아요, 지워진 팩)을 지킨다. */
class PackCommentApiTest extends IntegrationTest {

    private static final String COMMENTS = "/api/starterPack/{packId}/comments";
    private static final String COMMENT = "/api/starterPack/comments/{commentId}";
    private static final String LIKE = "/api/starterPack/comments/{commentId}/like";
    private static final String PACK = "/api/starterPack/packs/{id}";

    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired PackCommentService packCommentService;

    private MockHttpServletRequestBuilder as(Member member, MockHttpServletRequestBuilder request) {
        return request.cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private ResultActions write(Member member, Pack pack, String content) throws Exception {
        return mvc.perform(as(member, post(COMMENTS, pack.getId())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + content + "\"}"));
    }

    private ResultActions like(Member member, PackComment comment) throws Exception {
        return mvc.perform(as(member, post(LIKE, comment.getId())));
    }

    private void deletePack(Member owner, Pack pack) throws Exception {
        mvc.perform(as(owner, delete(PACK, pack.getId()))).andExpect(status().isNoContent());
    }

    /** 실제 요청처럼, 다음 요청이 앞 요청의 객체를 들고 있지 않게 한다. */
    private void detach() {
        em.flush();
        em.clear();
    }

    private int likeCountInDb(PackComment comment) {
        em.flush();
        return jdbc.queryForObject("select like_count from pack_comment where id = ?", Integer.class, comment.getId());
    }

    private int likeRows(PackComment comment) {
        em.flush();
        return jdbc.queryForObject("select count(*) from pack_comment_like where comment_id = ?", Integer.class,
                comment.getId());
    }

    @Test
    void 목록_원소는_계약의_칸과_같다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        fx.comment(fx.member("댓글쓴이"), pack);

        ResultActions list = mvc.perform(get(COMMENTS, pack.getId())).andExpect(status().isOk());

        ContractAssert.hasExactKeys(list, "$.content[0]", "id", "parentId", "content", "isDeleted", "createdAt",
                "updatedAt", "author", "isMine", "likeCount", "isLiked");
        ContractAssert.hasExactKeys(list, "$.content[0].author", "id", "name", "profileImageUrl");
        list.andExpect(jsonPath("$.content[0].likeCount").value(0))
                .andExpect(jsonPath("$.content[0].author.profileImageUrl").value(""));
    }

    @Test
    void 작성자_name은_닉네임이다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        Member writer = fx.member("댓글쓴이");

        ResultActions written = write(writer, pack, "잘 봤어요").andExpect(status().isCreated())
                .andExpect(jsonPath("$.author.name").value("댓글쓴이"))
                .andExpect(jsonPath("$.author.id").value(writer.getUserId()))
                .andExpect(jsonPath("$.isMine").value(true))
                .andExpect(jsonPath("$.likeCount").value(0))
                .andExpect(jsonPath("$.isLiked").value(false));
        ContractAssert.hasExactKeys(written, "$", "id", "parentId", "content", "isDeleted", "createdAt", "updatedAt",
                "author", "isMine", "likeCount", "isLiked");

        mvc.perform(get(COMMENTS, pack.getId())).andExpect(jsonPath("$.content[0].author.name").value("댓글쓴이"));
    }

    @Test
    void 내_댓글은_isMine이_참이다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        Member me = fx.member("나");
        fx.comment(me, pack);
        fx.comment(fx.member("남"), pack);

        mvc.perform(get(COMMENTS, pack.getId()).cookie(fx.loginCookie(me))).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].isMine").value(true))
                .andExpect(jsonPath("$.content[1].isMine").value(false));
    }

    @Test
    void 로그인_안_하면_isMine과_isLiked는_거짓이다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        Member reader = fx.member("읽는이");
        PackComment comment = fx.comment(reader, pack);
        like(reader, comment).andExpect(status().isOk());

        mvc.perform(get(COMMENTS, pack.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].isMine").value(false))
                .andExpect(jsonPath("$.content[0].isLiked").value(false))
                .andExpect(jsonPath("$.content[0].likeCount").value(1));
        mvc.perform(get(COMMENTS, pack.getId()).cookie(fx.loginCookie(reader)))
                .andExpect(jsonPath("$.content[0].isLiked").value(true));
    }

    @Test
    void 댓글_좋아요를_두_번_누르면_켜졌다_꺼진다() throws Exception {
        Member reader = fx.member("읽는이");
        PackComment comment = fx.comment(fx.member("댓글쓴이"), fx.pack(fx.member("글쓴이")));

        ResultActions on = like(reader, comment).andExpect(status().isOk())
                .andExpect(jsonPath("$.likeCount").value(1))
                .andExpect(jsonPath("$.isLiked").value(true));
        ContractAssert.hasExactKeys(on, "$", "likeCount", "isLiked");
        assertThat(likeCountInDb(comment)).isEqualTo(1);
        assertThat(likeRows(comment)).isEqualTo(1);

        like(reader, comment).andExpect(status().isOk())
                .andExpect(jsonPath("$.likeCount").value(0))
                .andExpect(jsonPath("$.isLiked").value(false));
        assertThat(likeCountInDb(comment)).isZero();
        assertThat(likeRows(comment)).isZero();
    }

    @Test
    void 지운_댓글에_좋아요는_404() throws Exception {
        Member writer = fx.member("댓글쓴이");
        Member reader = fx.member("읽는이");
        Member owner = fx.member("글쓴이");
        PackComment deleted = fx.comment(writer, fx.pack(owner));
        mvc.perform(as(writer, delete(COMMENT, deleted.getId()))).andExpect(status().isNoContent());
        Pack deletedPack = fx.pack(owner);
        PackComment onDeletedPack = fx.comment(writer, deletedPack);
        deletePack(owner, deletedPack);

        like(reader, deleted).andExpect(status().isNotFound());
        like(reader, onDeletedPack).andExpect(status().isNotFound());
        mvc.perform(as(reader, post(LIKE, 999_999_999L))).andExpect(status().isNotFound());

        assertThat(likeRows(deleted)).isZero();
        assertThat(likeRows(onDeletedPack)).isZero();
    }

    @Test
    void 지워진_팩의_댓글_목록은_404() throws Exception {
        Member owner = fx.member("글쓴이");
        Pack pack = fx.pack(owner);
        fx.comment(fx.member("댓글쓴이"), pack);
        deletePack(owner, pack);

        mvc.perform(get(COMMENTS, pack.getId())).andExpect(status().isNotFound());
        write(fx.member("읽는이"), pack, "늦은 댓글").andExpect(status().isNotFound());
    }

    @Test
    void 댓글을_쓰면_팩의_commentCount가_늘고_지우면_준다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        Member writer = fx.member("댓글쓴이");

        String written = write(writer, pack, "잘 봤어요").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get(PACK, pack.getId())).andExpect(jsonPath("$.commentCount").value(1));

        Number commentId = com.jayway.jsonpath.JsonPath.read(written, "$.id");
        mvc.perform(as(writer, delete(COMMENT, commentId.longValue()))).andExpect(status().isNoContent());
        mvc.perform(get(PACK, pack.getId())).andExpect(jsonPath("$.commentCount").value(0));
    }

    @Test
    void 남의_댓글은_못_지운다_403() throws Exception {
        PackComment comment = fx.comment(fx.member("댓글쓴이"), fx.pack(fx.member("글쓴이")));

        mvc.perform(as(fx.member("다른회원"), delete(COMMENT, comment.getId()))).andExpect(status().isForbidden());

        mvc.perform(get(COMMENTS, comment.getPack().getId()))
                .andExpect(jsonPath("$.content[0].isDeleted").value(false));
    }

    @Test
    void 없는_댓글_지우기는_404() throws Exception {
        mvc.perform(as(fx.member("회원"), delete(COMMENT, 999_999_999L))).andExpect(status().isNotFound());
    }

    @Test
    void 탈퇴한_회원의_댓글은_작성자가_탈퇴한_회원이다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        Member leaver = fx.member("떠나는회원");
        fx.comment(leaver, pack);

        mvc.perform(as(leaver, delete("/api/auth/me"))).andExpect(status().isNoContent());

        detach();
        mvc.perform(get(COMMENTS, pack.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].author.name").value("탈퇴한 회원"))
                .andExpect(jsonPath("$.content[0].author.profileImageUrl").value(""));
    }

    @Test
    void clearLikes는_그_회원의_댓글_좋아요만_지우고_세는_칸을_줄인다() throws Exception {
        Member demo = fx.demo();
        Member other = fx.member("다른회원");
        Pack pack = fx.pack(fx.member("글쓴이"));
        PackComment both = fx.comment(fx.member("댓글쓴이"), pack);
        PackComment onlyDemo = fx.comment(fx.member("댓글쓴이2"), pack);
        like(demo, both).andExpect(status().isOk());
        like(other, both).andExpect(status().isOk());
        like(demo, onlyDemo).andExpect(status().isOk());
        detach();

        packCommentService.clearLikes(demo);

        assertThat(likeCountInDb(both)).isEqualTo(1);
        assertThat(likeRows(both)).isEqualTo(1);
        assertThat(likeCountInDb(onlyDemo)).isZero();
        assertThat(likeRows(onlyDemo)).isZero();
    }

    @Test
    void 꺾쇠가_든_댓글은_쓴_그대로_돌아온다() throws Exception {
        Member writer = fx.member("댓글쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));

        write(writer, pack, "a <3 b -> c").andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("a <3 b -> c"));
        detach();

        mvc.perform(get(COMMENTS, pack.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].content").value("a <3 b -> c"));
    }

    @Test
    void 꺾쇠가_들어도_500자까지_쓸_수_있다() throws Exception {
        write(fx.member("댓글쓴이"), fx.pack(fx.member("글쓴이")), "가".repeat(498) + "<3")
                .andExpect(status().isCreated());
    }

    @Test
    void 목록은_요청의_sort를_따르지_않고_먼저_쓴_순서다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        Member writer = fx.member("댓글쓴이");
        PackComment first = fx.comment(writer, pack);
        fx.comment(writer, pack);
        detach();

        mvc.perform(get(COMMENTS, pack.getId()).queryParam("sort", "id,desc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(first.getId()));
        mvc.perform(get(COMMENTS, pack.getId()).queryParam("sort", "nope,asc")).andExpect(status().isOk());
        mvc.perform(get(COMMENTS, pack.getId()).queryParam("sort", "author.email,asc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(first.getId()));
    }

    private long idOf(ResultActions written) throws Exception {
        return ((Number) com.jayway.jsonpath.JsonPath.read(
                written.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id"))
                .longValue();
    }

    private ResultActions reply(Member member, Pack pack, long parentId) throws Exception {
        return mvc.perform(as(member, post(COMMENTS, pack.getId())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"답글\",\"parentId\":" + parentId + "}"));
    }

    @Test
    void 답글_없는_지운_댓글은_목록에서_빠진다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        Member writer = fx.member("댓글쓴이");
        long deleted = idOf(write(writer, pack, "지울 댓글"));
        long kept = idOf(write(writer, pack, "남는 댓글"));

        mvc.perform(as(writer, delete(COMMENT, deleted))).andExpect(status().isNoContent());
        detach();

        mvc.perform(get(COMMENTS, pack.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(kept));
    }

    @Test
    void 답글이_남은_지운_댓글은_자리를_남기고_지운_답글은_빠진다() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        Member writer = fx.member("댓글쓴이");
        Member replier = fx.member("답글쓴이");
        long root = idOf(write(writer, pack, "지울 댓글"));
        long liveReply = idOf(reply(replier, pack, root));
        long deletedReply = idOf(reply(replier, pack, root));

        mvc.perform(as(writer, delete(COMMENT, root))).andExpect(status().isNoContent());
        mvc.perform(as(replier, delete(COMMENT, deletedReply))).andExpect(status().isNoContent());
        detach();

        mvc.perform(get(COMMENTS, pack.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(root))
                .andExpect(jsonPath("$.content[0].isDeleted").value(true))
                .andExpect(jsonPath("$.content[0].content").value(""))
                .andExpect(jsonPath("$.content[1].id").value(liveReply));
    }
}
