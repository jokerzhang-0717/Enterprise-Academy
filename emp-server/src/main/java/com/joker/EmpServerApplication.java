package com.joker;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
// 关掉浏览器不交卷的答卷靠定时任务收
@EnableScheduling
public class EmpServerApplication {

// 业务时间统一按 Asia/Shanghai
    private static final String BUSINESS_TIME_ZONE = "Asia/Shanghai";

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone(BUSINESS_TIME_ZONE));
        SpringApplication.run(EmpServerApplication.class, args);
    }

}