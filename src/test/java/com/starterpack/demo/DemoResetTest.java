package com.starterpack.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.starterpack.feed.entity.Feed;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.pack.entity.PackComment;
import com.starterpack.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

/** 데모 계정이 만든 것만 지우고, 다른 회원과 운영 계정의 것은 그대로 둔다. */
class DemoResetTest extends IntegrationTest {

    @Autowired DemoResetService demoResetService;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;

    private Member demo;
    private Member other;

    @BeforeEach
    void members() {
        demo = fx.demo();
        other = fx.member("다른회원");
    }

    private MockHttpServletRequestBuilder as(Member member, MockHttpServletRequestBuilder request) {
        return request.cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private long review(Member writer, Pack pack, String imageUrl) throws Exception {
        String image = imageUrl == null ? "" : ",\"imageUrl\":\"" + imageUrl + "\"";
        String response = mvc.perform(as(writer, post("/api/feeds")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packId\":" + pack.getId() + ",\"description\":\"써 봤어요\"" + image + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.feedId")).longValue();
    }

    private long comment(Member writer, Pack pack) throws Exception {
        String response = mvc.perform(as(writer, post("/api/starterPack/{packId}/comments", pack.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"댓글\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private void press(Member member, String url, Object id) throws Exception {
        mvc.perform(as(member, post(url, id))).andExpect(status().isOk());
    }

    /** 실제처럼, 되돌리는 일이 앞 요청의 객체를 들고 있지 않게 한다. */
    private void reset() {
        em.flush();
        em.clear();
        demoResetService.reset();
        em.flush();
        em.clear();
    }

    private int number(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private static String photoOf(Member member, String dir) {
        return "/api/files/" + dir + "/" + member.getUserId() + "-" + UUID.randomUUID() + ".jpg";
    }

    @Test
    void 데모가_올린_팩은_지워지고_사진_파일도_지운다() throws Exception {
        Pack pack = fx.pack(demo);
        String photo = photoOf(demo, "packs");
        pack.setMainImageUrl(photo);

        reset();

        mvc.perform(get("/api/starterPack/packs/{id}", pack.getId())).andExpect(status().isNotFound());
        assertThat(number("select count(*) from pack where id = ? and deleted_at is not null", pack.getId())).isOne();
        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().key()).isEqualTo(photo.substring("/api/files/".length()));
    }

    @Test
    void 데모가_쓴_후기는_지워지고_그_팩의_reviewCount가_준다() throws Exception {
        Pack pack = fx.pack(other);
        long mine = review(demo, pack, photoOf(demo, "feed"));
        long theirs = review(other, pack, null);

        reset();

        assertThat(number("select count(*) from feed where id = ?", mine)).isZero();
        assertThat(number("select count(*) from feed where id = ?", theirs)).isOne();
        assertThat(number("select review_count from pack where id = ?", pack.getId())).isOne();
        verify(s3).deleteObject(org.mockito.ArgumentMatchers.any(DeleteObjectRequest.class));
    }

    @Test
    void 데모가_쓴_댓글은_지워지고_commentCount가_준다() throws Exception {
        Pack pack = fx.pack(other);
        long mine = comment(demo, pack);
        long theirs = comment(other, pack);

        reset();

        assertThat(number("select count(*) from pack_comment where id = ? and is_deleted", mine)).isOne();
        assertThat(number("select count(*) from pack_comment where id = ? and is_deleted", theirs)).isZero();
        assertThat(number("select comment_count from pack where id = ?", pack.getId())).isOne();
        // 되돌린 댓글이 빈 줄로 남아 쌓이지 않는다.
        mvc.perform(get("/api/starterPack/{packId}/comments", pack.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(theirs));
    }

    @Test
    void 데모의_좋아요와_저장은_취소되고_세는_칸이_준다() throws Exception {
        Pack pack = fx.pack(other);
        PackComment comment = fx.comment(other, pack);
        Feed review = fx.review(other, pack);
        for (Member member : new Member[] {demo, other}) {
            press(member, "/api/starterPack/packs/{id}/like", pack.getId());
            press(member, "/api/starterPack/packs/{id}/bookmark", pack.getId());
            press(member, "/api/starterPack/comments/{id}/like", comment.getId());
            press(member, "/api/feeds/{id}/like", review.getId());
        }

        reset();

        assertThat(number("select like_count from pack where id = ?", pack.getId())).isOne();
        assertThat(number("select bookmark_count from pack where id = ?", pack.getId())).isOne();
        assertThat(number("select like_count from pack_comment where id = ?", comment.getId())).isOne();
        assertThat(number("select like_count from feed where id = ?", review.getId())).isOne();
        for (String table : new String[] {"pack_like", "pack_bookmark", "pack_comment_like", "feed_like"}) {
            assertThat(number("select count(*) from " + table + " where member_id = ?", demo.getUserId()))
                    .as(table).isZero();
            assertThat(number("select count(*) from " + table + " where member_id = ?", other.getUserId()))
                    .as(table).isOne();
        }
    }

    @Test
    void 지워진_팩에_남은_데모의_좋아요와_저장도_지운다() throws Exception {
        Pack pack = fx.pack(other);
        press(demo, "/api/starterPack/packs/{id}/like", pack.getId());
        press(demo, "/api/starterPack/packs/{id}/bookmark", pack.getId());
        mvc.perform(as(other, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/starterPack/packs/{id}", pack.getId()))).andExpect(status().isNoContent());

        reset();

        assertThat(number("select count(*) from pack_like where member_id = ?", demo.getUserId())).isZero();
        assertThat(number("select count(*) from pack_bookmark where member_id = ?", demo.getUserId())).isZero();
    }

    @Test
    void 다른_회원이_데모의_팩에_쓴_후기는_남고_packDeleted가_참이다() throws Exception {
        Pack pack = fx.pack(demo);
        long id = review(other, pack, null);

        reset();

        mvc.perform(get("/api/feeds").queryParam("memberId", other.getUserId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].feedId").value(id))
                .andExpect(jsonPath("$.content[0].packDeleted").value(true));
    }

    @Test
    void 운영_계정과_다른_회원의_글은_그대로다() throws Exception {
        Pack pack = fx.pack(other);
        long review = review(other, pack, null);
        long comment = comment(other, pack);
        press(other, "/api/starterPack/packs/{id}/like", pack.getId());

        reset();

        assertThat(number("select count(*) from pack where id <= 17 and deleted_at is null")).isEqualTo(17);
        assertThat(number("select count(*) from pack where id = ? and deleted_at is null", pack.getId())).isOne();
        assertThat(number("select count(*) from feed where id = ?", review)).isOne();
        assertThat(number("select count(*) from pack_comment where id = ? and not is_deleted", comment)).isOne();
        assertThat(number("select like_count from pack where id = ?", pack.getId())).isOne();
        assertThat(number("select review_count from pack where id = ?", pack.getId())).isOne();
        assertThat(number("select comment_count from pack where id = ?", pack.getId())).isOne();
    }

    @Test
    void 두_번_돌려도_결과가_같다() throws Exception {
        Pack mine = fx.pack(demo);
        Pack theirs = fx.pack(other);
        review(demo, theirs, null);
        comment(demo, theirs);
        comment(demo, mine);
        press(demo, "/api/starterPack/packs/{id}/like", theirs.getId());

        reset();
        reset();

        assertThat(number("select count(*) from pack where id = ? and deleted_at is not null", mine.getId())).isOne();
        assertThat(number("select review_count from pack where id = ?", theirs.getId())).isZero();
        assertThat(number("select comment_count from pack where id = ?", theirs.getId())).isZero();
        assertThat(number("select like_count from pack where id = ?", theirs.getId())).isZero();
        assertThat(number("select count(*) from feed where member_id = ?", demo.getUserId())).isZero();
    }

    @Test
    void 예약은_매일_04시_한국_시간이다() throws Exception {
        Scheduled scheduled = DemoResetJob.class.getDeclaredMethod("run").getAnnotation(Scheduled.class);

        assertThat(scheduled.cron()).isEqualTo("0 0 4 * * *");
        assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
    }

    @Test
    void 데모의_닉네임_소개_사진이_처음_값으로_돌아간다() {
        demo.setNickname("바꾼이름");
        demo.setBio("소개");
        demo.setProfileImageUrl(photoOf(demo, "profile"));

        reset();

        Member after = fx.demo();
        assertThat(after.getNickname()).isEqualTo("데모 계정");
        assertThat(after.getBio()).isNull();
        assertThat(after.getProfileImageUrl()).isNull();
    }

    @Test
    void 데모가_올린_프로필_사진_파일을_지운다() {
        String photo = photoOf(demo, "profile");
        demo.setProfileImageUrl(photo);

        reset();

        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().key()).isEqualTo(photo.substring("/api/files/".length()));
    }

    /** 데모가 만든 것이 있어도(지우는 메서드가 영속성 컨텍스트를 비운다) 프로필이 돌아간다. */
    @Test
    void 지울_글이_있어도_프로필이_처음_값으로_돌아간다() throws Exception {
        comment(demo, fx.pack(other));
        fx.pack(demo);
        // 댓글 요청이 영속성 컨텍스트를 비워서 앞의 demo 는 떨어져 있다. 다시 읽어 고친다.
        Member changed = fx.demo();
        changed.setNickname("바꾼이름");
        changed.setBio("소개");

        reset();

        assertThat(number("select count(*) from member where user_id = ? and nickname = '데모 계정' and bio is null",
                demo.getUserId())).isOne();
    }

    /**
     * MySQL 의 유일 제약은 빈칸 글자가 달라도(전각 빈칸 등) 같은 닉네임으로 본다. 자바의 equals 로는 가려낼 수 없다.
     * 그런 이름을 가진 회원이 있어도 되돌리기가 통째로 실패하지 않고, 데모 계정은 숫자를 붙인 이름으로 돌아간다.
     */
    @Test
    void 데모_계정과_겹치는_닉네임을_가진_회원이_있어도_되돌린다() {
        Pack pack = fx.pack(demo);
        demo.setNickname("바꾼이름");
        demo.setBio("소개");
        em.flush();
        fx.member("데모\u3000계정");

        reset();
        reset();

        Member after = fx.demo();
        assertThat(after.getNickname()).isEqualTo("데모 계정2");
        assertThat(after.getBio()).isNull();
        assertThat(number("select count(*) from pack where id = ? and deleted_at is not null", pack.getId())).isOne();
    }
}
