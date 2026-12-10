package com.joker.emp.security;

import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "emp.jwt")
public class JwtProperties {

  /** 旧版本的内置示例密钥，仅用于识别误配置：一旦生效会直接启动失败，不再作为默认值。 */
  public static final String DEFAULT_SECRET =
      "emp-academy-dev-secret-key-change-me-in-production-2025";

  /** HS256 密钥，至少 32 字节；由 EMP_JWT_SECRET 注入。 */
  private String secret = DEFAULT_SECRET;

  /** 访问 Token 有效期（分钟），默认 15 分钟。 */
  private long expireMinutes = 15;

  private String issuer = "emp-server";

  /** 允许跨域的前端地址；为空时 WebConfig 回退到本机 3000/5173 开发端口。 */
  private List<String> allowedOrigins;
}
