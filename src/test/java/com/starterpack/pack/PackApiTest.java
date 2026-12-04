package com.starterpack.pack;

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
import com.starterpack.category.entity.Category;
import com.starterpack.member.entity.Member;
import com.starterpack.pack.entity.Pack;
import com.starterpack.support.ContractAssert;
import com.starterpack.support.IntegrationTest;
import com.starterpack.pack.repository.PackRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

/** 팩 API 가 화면과 맺은 계약(응답 모양, 입력 규칙, 지우기)을 지킨다. */
class PackApiTest extends IntegrationTest {

    private static final String PACKS = "/api/starterPack/packs";
    private static final String PACK = "/api/starterPack/packs/{id}";

    @Autowired ObjectMapper json;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired PackRepository packRepository;

    private MockHttpServletRequestBuilder as(Member member, MockHttpServletRequestBuilder request) {
        return request.cookie(fx.loginCookie(member), new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private static Map<String, Object> item(String name, Object price, String linkUrl) {
        Map<String, Object> item = new HashMap<>();
        item.put("name", name);
        item.put("price", price);
        item.put("linkUrl", linkUrl);
        return item;
    }

    /** 규칙을 모두 지키는 본문. 품목 가격은 12000 + 8000 이다. */
    private Map<String, Object> body() {
        Map<String, Object> body = new HashMap<>();
        body.put("categoryId", fx.category().getId());
        body.put("name", "러닝 입문 팩");
        body.put("description", "처음 뛰는 사람에게");
        body.put("mainImageUrl", "");
        body.put("items", new ArrayList<>(List.of(
                item("러닝화", 12000, "https://example.com/shoes"),
                item("양말", 8000, "https://example.com/socks"))));
        body.put("hashtagNames", List.of("러닝", "입문"));
        return body;
    }

    private Map<String, Object> body(String key, Object value) {
        Map<String, Object> body = body();
        body.put(key, value);
        return body;
    }

    private ResultActions create(Member member, Map<String, Object> body) throws Exception {
        return mvc.perform(as(member, post(PACKS)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private ResultActions update(Member member, long id, Map<String, Object> body) throws Exception {
        return mvc.perform(as(member, patch(PACK, id)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private static long idOf(ResultActions created) throws Exception {
        return ((Number) JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long created(Member member, Map<String, Object> body) throws Exception {
        return idOf(create(member, body).andExpect(status().isCreated()));
    }

    private static String photoOf(Member member) {
        return "/api/files/packs/" + member.getUserId() + "-" + UUID.randomUUID() + ".jpg";
    }

    private static String keyOf(String photoUrl) {
        return photoUrl.substring("/api/files/".length());
    }

    /** 실제 요청처럼, 다음 요청이 앞 요청의 객체를 들고 있지 않게 한다. */
    private void detach() {
        em.flush();
        em.clear();
    }

    private Map<String, Object> row(long packId) {
        em.flush();
        return jdbc.queryForMap("select * from pack where id = ?", packId);
    }

    @Test
    void 목록은_packs로_감싸고_계약의_칸과_같다() throws Exception {
        long id = created(fx.member("글쓴이"), body());

        ResultActions list = mvc.perform(get(PACKS)).andExpect(status().isOk());

        List<Integer> ids = JsonPath.read(list.andReturn().getResponse().getContentAsString(), "$.packs[*].id");
        String pack = "$.packs[" + ids.indexOf((int) id) + "]";
        ContractAssert.hasExactKeys(list, pack, "id", "name", "description", "categoryId", "categoryName", "price",
                "mainImageUrl", "items", "hashtags", "likeCount", "bookmarkCount", "commentCount", "reviewCount",
                "authorNickname", "authorProfileImageUrl", "memberId", "createdAt", "updatedAt",
                "interactionStatusResponseDto");
        ContractAssert.hasExactKeys(list, pack + ".items[0]", "name", "linkUrl", "price", "description", "imageUrl");
        ContractAssert.hasExactKeys(list, pack + ".hashtags[0]", "id", "hashtagName");
        ContractAssert.hasExactKeys(list, pack + ".interactionStatusResponseDto", "isLiked", "isBookmarked");
        list.andExpect(jsonPath(pack + ".items[0].description").value(""))
                .andExpect(jsonPath(pack + ".items[0].imageUrl").value(""))
                .andExpect(jsonPath(pack + ".authorNickname").value("글쓴이"))
                .andExpect(jsonPath(pack + ".authorProfileImageUrl").value(""))
                .andExpect(jsonPath(pack + ".reviewCount").value(0));
    }

    @Test
    void 합계는_품목_가격의_합이다() throws Exception {
        Member owner = fx.member("글쓴이");

        long id = idOf(create(owner, body("price", 999)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.price").value(20000)));

        detach();
        mvc.perform(get(PACK, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(20000))
                .andExpect(jsonPath("$.items[0].price").value(12000))
                .andExpect(jsonPath("$.items[1].price").value(8000));
    }

    @Test
    void 만들면_작성_시각이_한국_시간이다() throws Exception {
        String response = create(fx.member("글쓴이"), body()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        LocalDateTime createdAt = LocalDateTime.parse(JsonPath.read(response, "$.createdAt"));
        LocalDateTime seoulNow = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
        assertThat(Math.abs(ChronoUnit.SECONDS.between(createdAt, seoulNow))).isLessThan(60);
        assertThat(JsonPath.<String>read(response, "$.updatedAt")).isNotBlank();
    }

    @Test
    void 사진이_없으면_mainImageUrl은_빈_글자다() throws Exception {
        Map<String, Object> noPhoto = body();
        noPhoto.remove("mainImageUrl");
        create(fx.member("글쓴이"), noPhoto).andExpect(status().isCreated())
                .andExpect(jsonPath("$.mainImageUrl").value(""));

        Pack stored = fx.pack(fx.member("예전글쓴이"));
        mvc.perform(get(PACK, stored.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.mainImageUrl").value(""))
                .andExpect(jsonPath("$.description").value(""));
    }

    @Test
    void 품목이_없으면_400() throws Exception {
        create(fx.member("글쓴이"), body("items", List.of())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void 품목_가격이_없으면_400() throws Exception {
        Member owner = fx.member("글쓴이");

        for (Object price : new Object[] {null, -1, 100_000_000}) {
            create(owner, body("items", List.of(item("양말", price, "https://example.com/socks"))))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void 링크가_http가_아니면_400() throws Exception {
        Member owner = fx.member("글쓴이");

        for (String link : new String[] {"javascript:alert(1)", "coupang.com/x"}) {
            create(owner, body("items", List.of(item("양말", 1, link)))).andExpect(status().isBadRequest());
        }
    }

    @Test
    void 링크가_비어_있어도_만들어진다() throws Exception {
        create(fx.member("글쓴이"), body("items", List.of(item("양말", 0, ""))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].linkUrl").value(""))
                .andExpect(jsonPath("$.price").value(0));
    }

    @Test
    void 이름_41자는_400() throws Exception {
        Member owner = fx.member("글쓴이");

        create(owner, body("name", "가".repeat(41))).andExpect(status().isBadRequest());
        create(owner, body("name", "   ")).andExpect(status().isBadRequest());
        create(owner, body("name", "  " + "가".repeat(40) + "  ")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("가".repeat(40)));
    }

    @Test
    void 태그_11개는_400() throws Exception {
        Member owner = fx.member("글쓴이");
        List<String> eleven = IntStream.rangeClosed(1, 11).mapToObj(i -> "태그" + i).toList();

        create(owner, body("hashtagNames", eleven)).andExpect(status().isBadRequest());
        create(owner, body("hashtagNames", List.of("가".repeat(16)))).andExpect(status().isBadRequest());
        create(owner, body("hashtagNames", List.of("띄어 쓰기"))).andExpect(status().isBadRequest());
    }

    @Test
    void 없는_취미는_400() throws Exception {
        create(fx.member("글쓴이"), body("categoryId", 999_999_999)).andExpect(status().isBadRequest());
    }

    @Test
    void 남의_사진_주소를_넣으면_400() throws Exception {
        Member owner = fx.member("글쓴이");
        Member other = fx.member("다른회원");

        create(owner, body("mainImageUrl", photoOf(other))).andExpect(status().isBadRequest());

        long id = created(owner, body());
        update(owner, id, body("mainImageUrl", photoOf(other))).andExpect(status().isBadRequest());
    }

    @Test
    void 바깥_주소를_사진으로_넣으면_400() throws Exception {
        create(fx.member("글쓴이"), body("mainImageUrl", "https://evil.example/a.jpg"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 남의_팩은_고치지도_지우지도_못한다_403() throws Exception {
        long id = created(fx.member("글쓴이"), body());
        Member other = fx.member("다른회원");

        update(other, id, body()).andExpect(status().isForbidden());
        mvc.perform(as(other, delete(PACK, id))).andExpect(status().isForbidden());

        assertThat(row(id).get("deleted_at")).isNull();
    }

    @Test
    void 고치면_내용이_바뀌고_작성_시각은_그대로다() throws Exception {
        Member owner = fx.member("글쓴이");
        long id = created(owner, body());
        detach();
        String before = mvc.perform(get(PACK, id)).andReturn().getResponse().getContentAsString();

        Map<String, Object> changed = body("name", "고친 이름");
        changed.put("items", List.of(item("모자", 5000, "")));
        changed.put("hashtagNames", List.of("모자"));
        update(owner, id, changed).andExpect(status().isOk());

        detach();
        mvc.perform(get(PACK, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("고친 이름"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("모자"))
                .andExpect(jsonPath("$.price").value(5000))
                .andExpect(jsonPath("$.hashtags.length()").value(1))
                .andExpect(jsonPath("$.hashtags[0].hashtagName").value("모자"))
                .andExpect(jsonPath("$.createdAt").value(JsonPath.<String>read(before, "$.createdAt")));
    }

    @Test
    void 지우면_목록에서_빠지고_상세는_404() throws Exception {
        Member owner = fx.member("글쓴이");
        long id = created(owner, body());

        mvc.perform(as(owner, delete(PACK, id))).andExpect(status().isNoContent());

        mvc.perform(get(PACKS)).andExpect(jsonPath("$.packs[*].id", not(hasItem((int) id))));
        mvc.perform(get(PACK, id)).andExpect(status().isNotFound());
        update(owner, id, body()).andExpect(status().isNotFound());
        mvc.perform(as(owner, delete(PACK, id))).andExpect(status().isNotFound());
        assertThat(row(id).get("deleted_at")).isNotNull();
    }

    @Test
    void 지우면_사진_파일도_지운다() throws Exception {
        Member owner = fx.member("글쓴이");
        String photo = photoOf(owner);
        long id = created(owner, body("mainImageUrl", photo));

        mvc.perform(as(owner, delete(PACK, id))).andExpect(status().isNoContent());

        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().key()).isEqualTo(keyOf(photo));
    }

    @Test
    void 사진을_바꾸면_예전_파일을_지운다() throws Exception {
        Member owner = fx.member("글쓴이");
        String old = photoOf(owner);
        String replaced = photoOf(owner);
        long id = created(owner, body("mainImageUrl", old));

        update(owner, id, body("mainImageUrl", replaced)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mainImageUrl").value(replaced));

        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3).deleteObject(request.capture());
        assertThat(request.getValue().key()).isEqualTo(keyOf(old));
    }

    @Test
    void 지워진_팩에_좋아요와_저장은_404이고_세는_칸이_그대로다() throws Exception {
        Member owner = fx.member("글쓴이");
        Member reader = fx.member("읽는이");
        long id = created(owner, body());
        mvc.perform(as(owner, delete(PACK, id))).andExpect(status().isNoContent());

        mvc.perform(as(reader, post(PACK + "/like", id))).andExpect(status().isNotFound());
        mvc.perform(as(reader, post(PACK + "/bookmark", id))).andExpect(status().isNotFound());

        Map<String, Object> row = row(id);
        assertThat(((Number) row.get("like_count")).intValue()).isZero();
        assertThat(((Number) row.get("bookmark_count")).intValue()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from pack_like where pack_id = ?", Integer.class, id)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from pack_bookmark where pack_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void 좋아요를_두_번_누르면_켜졌다_꺼진다() throws Exception {
        Member reader = fx.member("읽는이");
        long id = fx.pack(fx.member("글쓴이")).getId();

        ResultActions on = mvc.perform(as(reader, post(PACK + "/like", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.likeCount").value(1))
                .andExpect(jsonPath("$.isLiked").value(true));
        ContractAssert.hasExactKeys(on, "$", "success", "likeCount", "isLiked");

        mvc.perform(as(reader, post(PACK + "/like", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.likeCount").value(0))
                .andExpect(jsonPath("$.isLiked").value(false));
    }

    @Test
    void 저장_응답에_bookmarkCount가_있다() throws Exception {
        Member reader = fx.member("읽는이");
        long id = fx.pack(fx.member("글쓴이")).getId();

        ResultActions on = mvc.perform(as(reader, post(PACK + "/bookmark", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.isBookmarked").value(true))
                .andExpect(jsonPath("$.bookmarkCount").value(1));
        ContractAssert.hasExactKeys(on, "$", "isBookmarked", "bookmarkCount");

        mvc.perform(as(reader, post(PACK + "/bookmark", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.isBookmarked").value(false))
                .andExpect(jsonPath("$.bookmarkCount").value(0));
    }

    @Test
    void 취미별_목록은_그_취미의_팩만_준다() throws Exception {
        Member owner = fx.member("글쓴이");
        Category running = fx.category();
        long inRunning = created(owner, body("categoryId", running.getId()));
        long inOther = created(owner, body());
        long deleted = created(owner, body("categoryId", running.getId()));
        mvc.perform(as(owner, delete(PACK, deleted))).andExpect(status().isNoContent());

        mvc.perform(get("/api/starterPack/categories/{id}/packs", running.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.packs[*].id", hasItem((int) inRunning)))
                .andExpect(jsonPath("$.packs[*].id", not(hasItem((int) inOther))))
                .andExpect(jsonPath("$.packs[*].id", not(hasItem((int) deleted))))
                .andExpect(jsonPath("$.packs[0].categoryName").value(running.getName()));
    }

    @Test
    void 탈퇴한_회원의_팩은_작성자가_탈퇴한_회원이다() throws Exception {
        Member owner = fx.member("떠나는회원");
        long id = created(owner, body());

        mvc.perform(as(owner, delete("/api/auth/me"))).andExpect(status().isNoContent());

        detach();
        mvc.perform(get(PACK, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.authorNickname").value("탈퇴한 회원"))
                .andExpect(jsonPath("$.authorProfileImageUrl").value(""));
    }

    @Test
    void 데모_계정은_운영_계정의_팩을_지울_수_없다_403() throws Exception {
        long id = fx.pack(fx.admin()).getId();

        mvc.perform(as(fx.demo(), delete(PACK, id))).andExpect(status().isForbidden());

        assertThat(row(id).get("deleted_at")).isNull();
    }

    @Test
    void 좋아요와_저장_수는_0_아래로_내려가지_않는다() {
        Pack pack = fx.pack(fx.member("글쓴이"));

        packRepository.decrementLikeCount(pack.getId());
        packRepository.decrementPackBookmarkCount(pack.getId());
        em.flush();

        assertThat(jdbc.queryForObject("select like_count from pack where id = ?", Integer.class, pack.getId()))
                .isZero();
        assertThat(jdbc.queryForObject("select bookmark_count from pack where id = ?", Integer.class, pack.getId()))
                .isZero();
    }
}
