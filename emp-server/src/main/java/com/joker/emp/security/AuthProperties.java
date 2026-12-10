package com.joker.emp.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 登录会话与限流配置 */
@Data
@Component
@ConfigurationProperties(prefix = "emp.auth")
public class AuthProperties {

/** 刷新令牌有效期，天 */
  private long refreshTokenDays = 7;

/** 媒体令牌有效期，小时 */
  private long mediaTokenHours = 12;

/** 同一工号加同一 IP 的失败次数上限 */
  private int maxLoginAttempts = 5;

/** 同一 IP 的失败次数上限，共用出口时给宽松点 */
  private int maxLoginIpAttempts = 60;

/** 同一工号跨 IP 的失败次数上限 */
  private int maxLoginAccountAttempts = 30;

/** 失败计数窗口，分钟 */
  private long loginWindowMinutes = 15;

/** 同一 IP 的注册次数上限 */
  private int maxRegisterAttempts = 5;

/** 注册限流窗口，分钟 */
  private long registerWindowMinutes = 60;

/** 是否信任 X-Forwarded-For，只有挂在可信代理后面才开 */
  private boolean trustForwardedHeaders = false;

/** 演示模式，只影响启动提示，不参与口令校验 */
  private boolean demoMode = false;
}
