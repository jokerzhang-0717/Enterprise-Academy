package com.joker.emp.security;

import com.joker.emp.common.BizException;
import java.time.Duration;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 基于 Redis 的登录 / 注册限流，防止无限次撞库。
 *
 * <p>失败计数分三个维度：
 * <ul>
 *   <li>工号 + 来源 IP（默认 5 次 / 15 分钟）：最紧的一道，只针对这一条链路。</li>
 *   <li>来源 IP（默认 60 次 / 15 分钟）：挡住单个出口对整库工号的扫射，多人共用 NAT 也放得下。</li>
 *   <li>工号（默认 30 次 / 15 分钟）：挡住换 IP 慢慢猜同一个账号。</li>
 * </ul>
 * 后两个维度用尽时不会把人永久挡在外面：口令正确照样能登录，只是被要求重设密码
 * （见 {@link #checkLoginBudget}），所以别人故意输错你的工号锁不死你。
 * 成功登录只清「工号 + IP」与工号维度的计数，<b>不清 IP 计数</b>：否则攻击者注册一个自己的账号
 * 登录一次就能把 IP 计数洗白，IP 限流等于没有。
 */
@Slf4j
@Component
public class LoginRateLimiter {

    private static final String LOGIN_PAIR_PREFIX = "auth:limit:login:pair:";
    private static final String LOGIN_ACCOUNT_PREFIX = "auth:limit:login:account:";
  private static final String LOGIN_IP_PREFIX = "auth:limit:login:ip:";
  private static final String REGISTER_IP_PREFIX = "auth:limit:register:ip:";
  private static final String CERT_VERIFY_IP_PREFIX = "auth:limit:cert-verify:ip:";
  /** 证书核验是公开接口，按 IP 每分钟最多 30 次，防止有人拿号码撞库。 */
  private static final int CERT_VERIFY_PER_MINUTE = 30;

  private final StringRedisTemplate redis;
  private final AuthProperties properties;

  public LoginRateLimiter(StringRedisTemplate redis, AuthProperties properties) {
    this.redis = redis;
    this.properties = properties;
  }

  /**
   * 登录前的预算检查。
   *
   * <p>来源 IP 维度仍然是<b>硬拦截</b>（挡住单个出口对整库工号的扫射）；「工号 + IP」与「工号」
   * 这两个维度只回报是否还有余量，由 {@code AuthService} 决定怎么处置：余量用完之后照样去验口令，
   * 口令错才用 429 拦住，口令对就放人进来但强制重设密码。
   *
   * <p>这样做是为了堵掉「拿别人工号故意输错几次，把人家账号锁 15 分钟」这条骚扰路径：
   * 本人从任何网络用自己的口令都能进得来，攻击者只浪费了自己的预算。
   *
   * @return true 表示「工号 + IP」与「工号」两个维度都还有余量
   */
  public boolean checkLoginBudget(String employeeNo, String ip) {
    if (count(LOGIN_IP_PREFIX + normalize(ip)) >= properties.getMaxLoginIpAttempts()) {
      throw BizException.tooManyRequests("当前网络登录失败次数过多，请稍后再试");
    }
    boolean pairLeft = count(pairKey(employeeNo, ip)) < properties.getMaxLoginAttempts();
    boolean accountLeft = count(LOGIN_ACCOUNT_PREFIX + normalize(employeeNo))
        < properties.getMaxLoginAccountAttempts();
    return pairLeft && accountLeft;
  }

  public void recordLoginFailure(String employeeNo, String ip) {
    Duration window = Duration.ofMinutes(properties.getLoginWindowMinutes());
    increment(pairKey(employeeNo, ip), window);
    increment(LOGIN_ACCOUNT_PREFIX + normalize(employeeNo), window);
    increment(LOGIN_IP_PREFIX + normalize(ip), window);
  }

  /**
   * 登录成功后清掉「工号 + IP」与工号维度的失败计数；IP 维度故意保留，见类注释。
   */
  public void resetLoginFailures(String employeeNo, String ip) {
    deleteKey(pairKey(employeeNo, ip));
    deleteKey(LOGIN_ACCOUNT_PREFIX + normalize(employeeNo));
  }

  private String pairKey(String employeeNo, String ip) {
    return LOGIN_PAIR_PREFIX + normalize(employeeNo) + "@" + normalize(ip);
  }

  private void deleteKey(String key) {
    try {
      redis.delete(key);
    } catch (DataAccessException exception) {
      log.warn("Redis login failure counter reset failed", exception);
    }
  }

  public void checkRegisterAllowed(String ip) {
    String key = REGISTER_IP_PREFIX + normalize(ip);
    long attempts = increment(key, Duration.ofMinutes(properties.getRegisterWindowMinutes()));
    if (attempts > properties.getMaxRegisterAttempts()) {
      throw BizException.tooManyRequests("注册过于频繁，请稍后再试");
    }
  }

  /** 证书公开核验限流：编号短、接口免登录，不限流等于把整库证书开成可枚举的。 */
  public void checkCertificateVerifyAllowed(String ip) {
    long hits = increment(CERT_VERIFY_IP_PREFIX + normalize(ip), Duration.ofMinutes(1));
    if (hits > CERT_VERIFY_PER_MINUTE) {
      throw BizException.tooManyRequests("核验请求过于频繁，请稍后再试");
    }
  }

  private long count(String key) {
    try {
      String value = redis.opsForValue().get(key);
      return value == null ? 0 : Long.parseLong(value);
    } catch (DataAccessException | NumberFormatException exception) {
      log.warn("Redis rate limit read failed", exception);
      return 0;
    }
  }

  private long increment(String key, Duration window) {
    try {
      Long value = redis.opsForValue().increment(key);
      if (value != null && value == 1L) {
        redis.expire(key, window);
      }
      return value == null ? 0 : value;
    } catch (DataAccessException exception) {
      log.warn("Redis rate limit write failed", exception);
      return 0;
    }
  }

  private String normalize(String value) {
    return value == null || value.isBlank() ? "unknown" : value.trim().toLowerCase();
  }
}
