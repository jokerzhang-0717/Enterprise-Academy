package com.joker;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
// 超时答卷要由定时任务兜底自动交卷，否则关掉浏览器不交卷的答卷会永远停在「作答中」
@EnableScheduling
public class EmpServerApplication {

    /**
     * 签到时间、考试窗口、请假起止日期全部用 LocalDateTime.now()/LocalTime.now()，
     * 而这些 API 取的是 JVM 默认时区。服务器若跑在 UTC（容器默认），
     * "18 点后签退""今天"这类判断会整体偏移 8 小时，且数据写进库后很难纠正。
     * 这里把默认时区钉死在业务时区，避免依赖部署环境的 TZ 设置。
     */
    private static final String BUSINESS_TIME_ZONE = "Asia/Shanghai";

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone(BUSINESS_TIME_ZONE));
        SpringApplication.run(EmpServerApplication.class, args);
    }

}