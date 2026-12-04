package com.starterpack;

import static org.assertj.core.api.Assertions.assertThat;

import com.starterpack.support.IntegrationTest;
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
    void Flyway_기록에_V1이_있다() {
        assertThat(jdbc.queryForObject(
                "select count(*) from flyway_schema_history where version='1'", Integer.class)).isEqualTo(1);
    }
}
