package com.joker.emp.security;

import com.joker.emp.common.BizException;
import java.time.Duration;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 登录限流，三个维度：工号+IP、IP、工号，窗口都是 15 分钟 */
@Slf4j
@Component
public class LoginRateLimiter {

    private static final String LOGIN_PAIR_PREFIX = "auth:limit:login:pair:";
    private static final String LOGIN_ACCOUNT_PREFIX = "auth:limit:login:account:";
  private static final String LOGIN_IP_PREFIX = "auth:limit:login:ip:";
  private static final String REGISTER_IP_PREFIX = "auth:limit:register:ip:";
  private static final String CERT_VERIFY_IP_PREFIX = "auth:limit:cert-verify:ip:";
/** 证书核验免登录，按 IP 每分钟 30 次 */
  private static final int CERT_VERIFY_PER_MINUTE = 30;

  private final StringRedisTemplate redis;
  private final AuthProperties properties;

  public LoginRateLimiter(StringRedisTemplate redis, AuthProperties properties) {
    this.redis = redis;
    this.properties = properties;
  }

/** 登录前查预算：IP 超了直接拦，另两个维度只回报余量 */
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

/** 登录成功后清计数，IP 那一维不清 */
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

/** 证书核验限流，防着有人拿编号一个个试 */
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
