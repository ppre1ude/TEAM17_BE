package com.starterpack;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class StarterPackApplication {

	// 서버가 어느 시간대에서 돌든(Railway는 UTC) 시각은 한국 시간으로 만들고 저장한다.
	static {
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
	}

	public static void main(String[] args) {
		SpringApplication.run(StarterPackApplication.class, args);
	}

}
