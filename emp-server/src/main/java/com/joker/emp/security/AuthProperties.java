package com.joker.emp.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 登录会话与限流配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "emp.auth")
public class AuthProperties {

  /** 刷新令牌有效期（天）。 */
  private long refreshTokenDays = 7;

  /**
   * 媒体令牌有效期（小时）。&lt;img&gt;/&lt;video&gt; 无法带 Authorization 头，
   * 登录后以 HttpOnly Cookie 下发，供 /files/view/** 校验。
   */
  private long mediaTokenHours = 12;

  /**
   * 同一个「工号 + 来源 IP」在窗口期内允许的连续登录失败次数。
   * 这是主闸门：只锁这一对组合，别人从别的网络仍能用正确口令登录，
   * 所以拿别人的工号故意输错密码没法把人锁在门外。
   */
  private int maxLoginAttempts = 5;

  /** 同一 IP 在窗口期内允许的登录失败次数（多人共用出口 IP 时给的宽松上限）。 */
  private int maxLoginIpAttempts = 60;

  /**
   * 同一工号跨 IP 的登录失败次数上限，兜住「换 IP 慢慢猜同一个账号」。
   * 这个维度天然可被用来骚扰：攻击者凑够次数就能让本人在窗口期内登不上，
   * 所以阈值给得比主闸门宽得多，本人成功登录也会清零。
   */
  private int maxLoginAccountAttempts = 30;

  /** 登录失败计数窗口（分钟）。 */
  private long loginWindowMinutes = 15;

  /** 同一 IP 在窗口期内允许的注册次数。 */
  private int maxRegisterAttempts = 5;

  /** 注册限流窗口（分钟）。 */
  private long registerWindowMinutes = 60;

  /** 是否信任 X-Forwarded-For / X-Real-IP；仅当应用部署在可信反向代理之后才开启。 */
  private boolean trustForwardedHeaders = false;

  /**
   * 演示模式：只用于演示数据集与启动提示，不参与任何口令校验。
   * 真实部署保持关闭；开启时启动日志会打印一条 WARN 提醒当前是演示环境。
   */
  private boolean demoMode = false;
}
