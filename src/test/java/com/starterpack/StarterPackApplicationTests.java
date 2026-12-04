package com.starterpack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.starterpack.feed.entity.Feed;
import com.starterpack.member.entity.Member;
import com.starterpack.support.IntegrationTest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class StarterPackApplicationTests extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void MySQL에서_Flyway가_만든_표가_엔티티와_맞는다() {
        // 컨텍스트가 뜨면 통과한다(ddl-auto: validate).
        assertThat(jdbc.queryForObject("select version()", String.class)).startsWith("8.");
    }

    @Test
    void 기본_시간대는_한국_시간이다() {
        assertThat(TimeZone.getDefault().getID()).isEqualTo("Asia/Seoul");
    }

    @Test
    void 저장한_시각은_엔티티에서도_DB에서도_한국_시간이다() {
        Member writer = fx.member("글쓴이");
        Feed review = fx.review(writer, fx.pack(writer));
        LocalDateTime seoulNow = LocalDateTime.now(ZoneId.of("Asia/Seoul"));

        LocalDateTime inDb = LocalDateTime.parse(jdbc.queryForObject(
                "select date_format(created_at, '%Y-%m-%dT%H:%i:%s') from feed where id = ?",
                String.class, review.getId()));

        assertThat(review.getCreatedAt()).isCloseTo(seoulNow, within(5, ChronoUnit.MINUTES));
        assertThat(inDb).isCloseTo(seoulNow, within(5, ChronoUnit.MINUTES));
    }

    @Test
    void Flyway_기록에_V1이_있다() {
        assertThat(jdbc.queryForObject(
                "select count(*) from flyway_schema_history where version='1'", Integer.class)).isEqualTo(1);
    }
}
