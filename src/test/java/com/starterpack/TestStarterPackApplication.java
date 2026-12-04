package com.starterpack;

import com.starterpack.support.TestcontainersConfig;
import org.springframework.boot.SpringApplication;

/** 로컬 실행용(./gradlew bootTestRun). Docker로 MySQL을 띄우고 test 프로필의 값으로 서버를 연다. */
public class TestStarterPackApplication {

    public static void main(String[] args) {
        SpringApplication.from(StarterPackApplication::main)
                .with(TestcontainersConfig.class)
                .withAdditionalProfiles("test")
                .run(args);
    }
}
