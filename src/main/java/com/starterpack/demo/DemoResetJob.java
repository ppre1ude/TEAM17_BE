package com.starterpack.demo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 매일 04시(한국 시간)에 데모 계정을 되돌린다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoResetJob {

    private final DemoResetService demoResetService;

    // ponytail: 서버가 한 대일 때만 맞다. 여러 대로 늘리면 같은 시각에 겹쳐 돈다(결과는 같지만 낭비). 그때 잠금을 둔다.
    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void run() {
        try {
            demoResetService.reset();
            log.info("데모 계정을 되돌렸습니다.");
        } catch (Exception e) {
            log.error("데모 계정을 되돌리지 못했습니다.", e);
        }
    }
}
