package com.joker.emp.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JwtService {

  /** 访问令牌：随 Authorization: Bearer 头发给前端，有效期 15 分钟。 */
  private static final String TOKEN_TYPE = "access";
  /** 媒体令牌：只用于 <img>/<video> 这类无法带自定义头的 GET 请求，走 HttpOnly Cookie。 */
  private static final String MEDIA_TOKEN_TYPE = "media";

  private final JwtProperties properties;
  private final SecretKey key;
  private final long mediaTokenSeconds;

  public JwtService(JwtProperties properties, AuthProperties authProperties, Environment environment) {
    this.properties = properties;
    this.mediaTokenSeconds = Math.max(1, authProperties.getMediaTokenHours()) * 3600L;
    String secret = properties.getSecret();
    boolean production = isProductionLike(environment);
    if (secret == null || secret.isBlank()) {
      // 显式把 EMP_JWT_SECRET 设成空串的情况：开发环境回落到内置密钥，生产环境直接拒绝。
      if (production) {
        throw new IllegalStateException(
            "未配置 emp.jwt.secret：生产环境必须通过环境变量 EMP_JWT_SECRET 提供至少 32 字节的随机密钥"
                + "（例如 openssl rand -base64 48），仓库不内置任何可猜测的默认密钥");
      }
      secret = JwtProperties.DEFAULT_SECRET;
    }
    if (JwtProperties.DEFAULT_SECRET.equals(secret)) {
      if (production) {
        throw new IllegalStateException(
            "emp.jwt.secret 仍是仓库内置的示例密钥，任何人都能伪造令牌；生产环境请改用 EMP_JWT_SECRET 提供独立密钥");
      }
      log.warn("emp.jwt.secret 正在使用仓库内置的开发密钥，仅限本地开发与演示；"
          + "对外部署请设置环境变量 EMP_JWT_SECRET 并启用 prod profile");
    }
    if (authProperties.isDemoMode()) {
      log.warn("演示模式已开启：当前按演示数据环境运行（不影响口令校验，口令为空的账号一律无法登录，"
          + "新建/重置账号固定生成一次性随机口令并强制首次登录改密）；真实部署请去掉 EMP_DEMO_MODE=true");
    }
    byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
    if (bytes.length < 32) {
      throw new IllegalStateException("emp.jwt.secret 至少需要 32 字节");
    }
    this.key = Keys.hmacShaKeyFor(bytes);
  }

  /** 新签发的访问令牌。 */
  public record IssuedAccessToken(String token, String jti, long expiresInSeconds) {
  }

  /** 生产（prod）profile 下必须显式提供独立密钥，不允许沿用内置开发密钥。 */
  private static boolean isProductionLike(Environment environment) {
    for (String profile : environment.getActiveProfiles()) {
      if ("prod".equalsIgnoreCase(profile) || "production".equalsIgnoreCase(profile)) {
        return true;
      }
    }
    String active = environment.getProperty("spring.profiles.active", "");
    return active.toLowerCase().contains("prod");
  }

  /** 解析后的访问令牌；凭证指纹用于在每次请求时校验账号状态。 */
  public record ParsedAccessToken(AuthUser user, String jti, String credentialFingerprint,
                                  Instant expiresAt) {
  }

  public IssuedAccessToken createAccessToken(AuthUser user, String credentialFingerprint) {
    Instant now = Instant.now();
    Instant expiresAt = now.plusSeconds(getExpireSeconds());
    String jti = UUID.randomUUID().toString();
    String token = Jwts.builder()
        .issuer(properties.getIssuer())
        .subject(String.valueOf(user.id()))
        .id(jti)
        .claim("typ", TOKEN_TYPE)
        .claim("cv", credentialFingerprint)
        .claim("uid", user.id())
        .claim("employeeNo", user.employeeNo())
        .claim("name", user.name())
        .claim("role", user.role())
        .claim("departmentId", user.departmentId())
        .issuedAt(Date.from(now))
        .expiration(Date.from(expiresAt))
        .signWith(key)
        .compact();
    return new IssuedAccessToken(token, jti, getExpireSeconds());
  }

  /**
   * 媒体令牌：只用于 /files/view/** 的图片、视频、附件读取。
   * 有效期长于访问令牌，因为 &lt;img&gt;/&lt;video&gt; 无法携带 Authorization 头，
   * 只能依赖登录时下发的 HttpOnly Cookie。
   */
  public IssuedAccessToken createMediaToken(AuthUser user, String credentialFingerprint) {
    Instant now = Instant.now();
    Instant expiresAt = now.plusSeconds(mediaTokenSeconds);
    String jti = UUID.randomUUID().toString();
    String token = Jwts.builder()
        .issuer(properties.getIssuer())
        .subject(String.valueOf(user.id()))
        .id(jti)
        .claim("typ", MEDIA_TOKEN_TYPE)
        .claim("cv", credentialFingerprint)
        .claim("uid", user.id())
        .claim("employeeNo", user.employeeNo())
        .claim("name", user.name())
        .claim("role", user.role())
        .issuedAt(Date.from(now))
        .expiration(Date.from(expiresAt))
        .signWith(key)
        .compact();
    return new IssuedAccessToken(token, jti, mediaTokenSeconds);
  }

  /**
   * 仅接受带 jti / typ=access / 凭证指纹的访问令牌。
   * 旧版本 12 小时令牌缺少这些声明，会直接失效并要求重新登录。
   */
  public ParsedAccessToken parseAccessToken(String token) {
    return parse(token, TOKEN_TYPE);
  }

  /** 仅接受 typ=media 的媒体令牌，防止把访问令牌与媒体令牌混用。 */
  public ParsedAccessToken parseMediaToken(String token) {
    return parse(token, MEDIA_TOKEN_TYPE);
  }

  /** 登出时用：不关心令牌类型，只要能解出 jti 就能把它拉黑。 */
  public ParsedAccessToken parseAnyToken(String token) {
    try {
      return parse(token, TOKEN_TYPE);
    } catch (IllegalArgumentException ex) {
      return parse(token, MEDIA_TOKEN_TYPE);
    }
  }

  private ParsedAccessToken parse(String token, String expectedType) {
    try {
      Claims claims = Jwts.parser()
          .verifyWith(key)
          .requireIssuer(properties.getIssuer())
          .build()
          .parseSignedClaims(token)
          .getPayload();
      String jti = claims.getId();
      String type = claims.get("typ", String.class);
      String fingerprint = claims.get("cv", String.class);
      if (jti == null || jti.isBlank() || !expectedType.equals(type)
          || fingerprint == null || fingerprint.isBlank()) {
        throw new IllegalArgumentException("登录状态已失效，请重新登录");
      }
      AuthUser user = new AuthUser(
          claims.get("uid", Number.class).longValue(),
          claims.get("employeeNo", String.class),
          claims.get("name", String.class),
          claims.get("role", Number.class).intValue(),
          claims.get("departmentId") == null ? null : claims.get("departmentId", Number.class).longValue()
      );
      return new ParsedAccessToken(user, jti, fingerprint, claims.getExpiration().toInstant());
    } catch (JwtException | IllegalArgumentException | NullPointerException ex) {
      throw new IllegalArgumentException("登录状态已失效，请重新登录");
    }
  }

  public long getExpireSeconds() {
    return properties.getExpireMinutes() * 60;
  }

  public long getMediaTokenSeconds() {
    return mediaTokenSeconds;
  }
}
