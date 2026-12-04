package com.starterpack.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.starterpack.feed.service.FeedService;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.support.ContractAssert;
import com.starterpack.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

/** 후기 API 가 화면과 맺은 계약(응답 모양, 거르기, 팩과의 관계)을 지킨다. */
class FeedApiTest extends IntegrationTest {

    private static final String FEEDS = "/api/feeds";
    private static final String FEED = "/api/feeds/{feedId}";
    private static final String PACK = "/api/starterPack/packs/{id}";

    @Autowired ObjectMapper json;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired FeedService feedService;

    private MockHttpServletRequestBuilder as(Member member, MockHttpServletRequestBuilder request) {
        return request.cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private ResultActions write(Member member, Object packId, String description, String imageUrl) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("packId", packId);
        body.put("description", description);
        if (imageUrl != null) {
            body.put("imageUrl", imageUrl);
        }
        return mvc.perform(as(member, post(FEEDS)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private long written(Member member, Pack pack, String description) throws Exception {
        return written(member, pack, description, null);
    }

    private long written(Member member, Pack pack, String description, String imageUrl) throws Exception {
        String response = write(member, pack.getId(), description, imageUrl).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.feedId")).longValue();
    }

    private ResultActions edit(Member member, long feedId, Map<String, Object> body) throws Exception {
        return mvc.perform(as(member, patch(FEED, feedId)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private ResultActions list(String query) throws Exception {
        return mvc.perform(get(FEEDS + "?size=100" + query)).andExpect(status().isOk());
    }

    private static String photoOf(Member member) {
        return "/api/files/feed/" + member.getUserId() + "-" + UUID.randomUUID() + ".jpg";
    }

    /** 실제 요청처럼, 다음 요청이 앞 요청의 객체를 들고 있지 않게 한다. */
    private void detach() {
        em.flush();
        em.clear();
    }

    private int reviewCount(Pack pack) {
        em.flush();
        return jdbc.queryForObject("select review_count from pack where id = ?", Integer.class, pack.getId());
    }

    @Test
    void 목록_원소는_계약의_칸과_같고_납작하다() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));
        long id = written(writer, pack, "써 보니 좋아요");

        ResultActions list = list("&packId=" + pack.getId());

        ContractAssert.hasExactKeys(list, "$.content[0]", "feedId", "packId", "description", "imageUrl", "feedType",
                "hashtags", "likeCount", "commentCount", "bookmarkCount", "createdAt", "author", "category",
                "packDeleted", "isLiked", "isBookmarked");
        ContractAssert.hasExactKeys(list, "$.content[0].author", "userId", "name", "profileImageUrl");
        ContractAssert.hasExactKeys(list, "$.content[0].category", "categoryId", "categoryName");
        list.andExpect(jsonPath("$.content[0].feedId").value(id))
                .andExpect(jsonPath("$.content[0].packId").value(pack.getId()))
                .andExpect(jsonPath("$.content[0].description").value("써 보니 좋아요"))
                .andExpect(jsonPath("$.content[0].feedType").value("REVIEW"))
                .andExpect(jsonPath("$.content[0].hashtags").isEmpty())
                .andExpect(jsonPath("$.content[0].likeCount").value(0))
                .andExpect(jsonPath("$.content[0].commentCount").value(0))
                .andExpect(jsonPath("$.content[0].bookmarkCount").value(0))
                .andExpect(jsonPath("$.content[0].author.name").value("후기쓴이"))
                .andExpect(jsonPath("$.content[0].author.profileImageUrl").value(""))
                .andExpect(jsonPath("$.content[0].category.categoryId").value(pack.getCategory().getId()))
                .andExpect(jsonPath("$.content[0].category.categoryName").value(pack.getCategory().getName()))
                .andExpect(jsonPath("$.content[0].packDeleted").value(false))
                .andExpect(jsonPath("$.content[0].isLiked").value(false))
                .andExpect(jsonPath("$.content[0].isBookmarked").value(false))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void packId로_거른다() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));
        long mine = written(writer, pack, "이 팩의 후기");
        long other = written(writer, fx.pack(fx.member("글쓴이2")), "다른 팩의 후기");

        list("&packId=" + pack.getId())
                .andExpect(jsonPath("$.content[*].feedId", hasItem((int) mine)))
                .andExpect(jsonPath("$.content[*].feedId", not(hasItem((int) other))));
    }

    @Test
    void categoryId로_거른다() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));
        long mine = written(writer, pack, "이 취미의 후기");
        long other = written(writer, fx.pack(fx.member("글쓴이2")), "다른 취미의 후기");

        list("&categoryId=" + pack.getCategory().getId())
                .andExpect(jsonPath("$.content[*].feedId", hasItem((int) mine)))
                .andExpect(jsonPath("$.content[*].feedId", not(hasItem((int) other))));
    }

    @Test
    void memberId로_거른다() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));
        long mine = written(writer, pack, "내 후기");
        long other = written(fx.member("다른회원"), pack, "남의 후기");

        list("&memberId=" + writer.getUserId())
                .andExpect(jsonPath("$.content[*].feedId", hasItem((int) mine)))
                .andExpect(jsonPath("$.content[*].feedId", not(hasItem((int) other))));
    }

    @Test
    void 최신순이고_sort를_보내도_500이_아니다() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));
        long first = written(writer, pack, "먼저 쓴 후기");
        long second = written(writer, pack, "나중에 쓴 후기");

        list("&packId=" + pack.getId() + "&sort=nope,asc")
                .andExpect(jsonPath("$.content[0].feedId").value(second))
                .andExpect(jsonPath("$.content[1].feedId").value(first));
        list("&packId=" + pack.getId() + "&sort=createdAt,asc")
                .andExpect(jsonPath("$.content[0].feedId").value(second));
    }

    @Test
    void 후기를_쓰면_팩의_reviewCount가_늘고_지우면_준다() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));

        long id = written(writer, pack, "써 보니 좋아요");
        assertThat(reviewCount(pack)).isEqualTo(1);
        detach();
        mvc.perform(get(PACK, pack.getId())).andExpect(jsonPath("$.reviewCount").value(1));

        mvc.perform(as(writer, delete(FEED, id))).andExpect(status().isNoContent());
        assertThat(reviewCount(pack)).isZero();
        list("&packId=" + pack.getId()).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void 없는_팩이나_지워진_팩에는_못_쓴다_404() throws Exception {
        Member owner = fx.member("글쓴이");
        Member writer = fx.member("후기쓴이");
        Pack deleted = fx.pack(owner);
        mvc.perform(as(owner, delete(PACK, deleted.getId()))).andExpect(status().isNoContent());

        write(writer, 999_999_999L, "없는 팩", null).andExpect(status().isNotFound());
        write(writer, deleted.getId(), "지워진 팩", null).andExpect(status().isNotFound());

        assertThat(reviewCount(deleted)).isZero();
    }

    @Test
    void 글이_비었거나_501자면_400() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));

        write(writer, pack.getId(), "   ", null).andExpect(status().isBadRequest());
        write(writer, pack.getId(), "가".repeat(501), null).andExpect(status().isBadRequest());
        write(writer, pack.getId(), "  " + "가".repeat(500) + "  ", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("가".repeat(500)));

        long id = written(writer, pack, "고칠 후기");
        edit(writer, id, Map.of("description", " ")).andExpect(status().isBadRequest());
    }

    @Test
    void 사진_없이_쓸_수_있고_imageUrl은_빈_글자다() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));

        write(writer, pack.getId(), "사진 없는 후기", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageUrl").value(""));
        write(writer, pack.getId(), "사진 칸이 빈 후기", "").andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageUrl").value(""));
        String photo = photoOf(writer);
        write(writer, pack.getId(), "사진 있는 후기", photo).andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageUrl").value(photo));
    }

    @Test
    void 남의_사진_주소를_넣으면_400() throws Exception {
        Member writer = fx.member("후기쓴이");
        Member other = fx.member("다른회원");
        Pack pack = fx.pack(fx.member("글쓴이"));

        write(writer, pack.getId(), "남의 사진", photoOf(other)).andExpect(status().isBadRequest());
        write(writer, pack.getId(), "바깥 사진", "https://evil.example/a.jpg").andExpect(status().isBadRequest());
        write(writer, pack.getId(), "팩 사진 자리",
                "/api/files/packs/" + writer.getUserId() + "-" + UUID.randomUUID() + ".jpg")
                .andExpect(status().isBadRequest());

        long id = written(writer, pack, "고칠 후기");
        edit(writer, id, Map.of("description", "고친 후기", "imageUrl", photoOf(other)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 팩을_지워도_후기는_남고_packDeleted가_참이다() throws Exception {
        Member owner = fx.member("글쓴이");
        Pack pack = fx.pack(owner);
        long id = written(fx.member("후기쓴이"), pack, "지워질 팩의 후기");

        mvc.perform(as(owner, delete(PACK, pack.getId()))).andExpect(status().isNoContent());

        detach();
        list("&categoryId=" + pack.getCategory().getId())
                .andExpect(jsonPath("$.content[0].feedId").value(id))
                .andExpect(jsonPath("$.content[0].packDeleted").value(true))
                .andExpect(jsonPath("$.content[0].packId").value(pack.getId()))
                .andExpect(jsonPath("$.content[0].category.categoryId").value(pack.getCategory().getId()))
                .andExpect(jsonPath("$.content[0].category.categoryName").value(pack.getCategory().getName()));
    }

    @Test
    void 남의_후기는_고치지도_지우지도_못한다_403() throws Exception {
        Pack pack = fx.pack(fx.member("글쓴이"));
        long id = written(fx.member("후기쓴이"), pack, "내 후기");
        Member other = fx.member("다른회원");

        edit(other, id, Map.of("description", "남이 고침")).andExpect(status().isForbidden());
        mvc.perform(as(other, delete(FEED, id))).andExpect(status().isForbidden());

        list("&packId=" + pack.getId()).andExpect(jsonPath("$.content[0].description").value("내 후기"));
    }

    @Test
    void 고치면_글이_바뀌고_사진을_바꾸면_예전_파일을_지운다() throws Exception {
        Member writer = fx.member("후기쓴이");
        Pack pack = fx.pack(fx.member("글쓴이"));
        String old = photoOf(writer);
        String replaced = photoOf(writer);
        long id = written(writer, pack, "처음 쓴 후기", old);

        edit(writer, id, Map.of("description", "글만 고침")).andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("글만 고침"))
                .andExpect(jsonPath("$.imageUrl").value(old))
                .andExpect(jsonPath("$.packId").value(pack.getId()));
        edit(writer, id, Map.of("description", "사진도 고침", "imageUrl", replaced)).andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(replaced));

        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().key()).isEqualTo(old.substring("/api/files/".length()));
    }

    @Test
    void 지우면_사진_파일도_지운다() throws Exception {
        Member writer = fx.member("후기쓴이");
        String photo = photoOf(writer);
        long id = written(writer, fx.pack(fx.member("글쓴이")), "사진 있는 후기", photo);

        mvc.perform(as(writer, delete(FEED, id))).andExpect(status().isNoContent());

        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().key()).isEqualTo(photo.substring("/api/files/".length()));
    }

    @Test
    void 좋아요를_두_번_누르면_켜졌다_꺼진다() throws Exception {
        Member reader = fx.member("읽는이");
        Pack pack = fx.pack(fx.member("글쓴이"));
        long id = written(fx.member("후기쓴이"), pack, "좋아요 받을 후기");

        ResultActions on = mvc.perform(as(reader, post(FEED + "/like", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.likeCount").value(1))
                .andExpect(jsonPath("$.isLiked").value(true));
        ContractAssert.hasExactKeys(on, "$", "success", "likeCount", "isLiked");
        mvc.perform(get(FEEDS + "?size=100&packId=" + pack.getId()).cookie(fx.loginCookie(reader)))
                .andExpect(jsonPath("$.content[0].isLiked").value(true))
                .andExpect(jsonPath("$.content[0].likeCount").value(1));

        mvc.perform(as(reader, post(FEED + "/like", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.likeCount").value(0))
                .andExpect(jsonPath("$.isLiked").value(false));
    }

    @Test
    void 탈퇴한_회원의_후기는_작성자가_탈퇴한_회원이다() throws Exception {
        Member leaver = fx.member("떠나는회원");
        Pack pack = fx.pack(fx.member("글쓴이"));
        written(leaver, pack, "남기고 가는 후기");

        mvc.perform(as(leaver, delete("/api/auth/me"))).andExpect(status().isNoContent());

        detach();
        list("&packId=" + pack.getId())
                .andExpect(jsonPath("$.content[0].author.name").value("탈퇴한 회원"))
                .andExpect(jsonPath("$.content[0].author.profileImageUrl").value(""));
    }

    @Test
    void clearLikes는_그_회원의_후기_좋아요만_지우고_세는_칸을_줄인다() throws Exception {
        Member demo = fx.demo();
        Member other = fx.member("다른회원");
        Pack pack = fx.pack(fx.member("글쓴이"));
        long both = written(fx.member("후기쓴이"), pack, "둘 다 누른 후기");
        long onlyDemo = written(fx.member("후기쓴이2"), pack, "데모만 누른 후기");
        mvc.perform(as(demo, post(FEED + "/like", both))).andExpect(status().isOk());
        mvc.perform(as(other, post(FEED + "/like", both))).andExpect(status().isOk());
        mvc.perform(as(demo, post(FEED + "/like", onlyDemo))).andExpect(status().isOk());
        detach();

        feedService.clearLikes(demo);

        em.flush();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select id, like_count, (select count(*) from feed_like l where l.feed_id = f.id) as likes"
                        + " from feed f where id in (?, ?) order by id", both, onlyDemo);
        assertThat(((Number) rows.get(0).get("like_count")).intValue()).isEqualTo(1);
        assertThat(((Number) rows.get(0).get("likes")).intValue()).isEqualTo(1);
        assertThat(((Number) rows.get(1).get("like_count")).intValue()).isZero();
        assertThat(((Number) rows.get(1).get("likes")).intValue()).isZero();
    }
}
