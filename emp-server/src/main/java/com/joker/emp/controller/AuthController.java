package com.joker.emp.controller;

import com.joker.emp.common.ApiResponse;
import com.joker.emp.security.AuthProperties;
import com.joker.emp.security.MediaSession;
import com.joker.emp.service.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/auth")
public class AuthController {

  private final AuthService authService;
  private final AuthProperties authProperties;

  public AuthController(AuthService authService, AuthProperties authProperties) {
    this.authService = authService;
    this.authProperties = authProperties;
  }

  @PostMapping("/login")
  public ApiResponse<Map<String, Object>> login(@Valid @RequestBody LoginRequest request,
      HttpServletRequest servletRequest, HttpServletResponse servletResponse) {
    Map<String, Object> session = authService.login(request.employeeNo(), request.password(),
        clientIp(servletRequest));
    writeMediaCookie(session, servletRequest, servletResponse);
    return ApiResponse.ok(session);
  }

  @PostMapping("/register")
  public ApiResponse<Map<String, Object>> register(@Valid @RequestBody RegisterRequest request,
      HttpServletRequest servletRequest) {
    return ApiResponse.ok(authService.register(request.name(), request.employeeNo(),
        request.password(), request.departmentId(), request.jobTitle(), request.email(),
        request.phone(), clientIp(servletRequest)));
  }

  /** 无需携带访问令牌；使用一次性刷新令牌换发新会话。 */
  @PostMapping("/refresh")
  public ApiResponse<Map<String, Object>> refresh(@Valid @RequestBody RefreshTokenRequest request,
      HttpServletRequest servletRequest, HttpServletResponse servletResponse) {
    Map<String, Object> session = authService.refresh(request.refreshToken());
    writeMediaCookie(session, servletRequest, servletResponse);
    return ApiResponse.ok(session);
  }

  @GetMapping("/me")
  public ApiResponse<Map<String, Object>> me() {
    return ApiResponse.ok(authService.me());
  }

  /** 新员工阅读完入职手册后调用，记录首次完成时间。 */
  @PostMapping("/onboarding/complete")
  public ApiResponse<Map<String, Object>> completeOnboarding() {
    return ApiResponse.ok(authService.completeOnboarding());
  }

  @PutMapping("/password")
  public ApiResponse<Map<String, Object>> changePassword(
      @Valid @RequestBody ChangePasswordRequest request,
      HttpServletRequest servletRequest, HttpServletResponse servletResponse) {
    // 改密会换发新令牌（旧令牌的凭证指纹失效），媒体 Cookie 一并刷新，
    // 前端直接拿返回的会话继续用，不需要重新登录。
    Map<String, Object> session = authService.changePassword(request.oldPassword(),
        request.newPassword());
    writeMediaCookie(session, servletRequest, servletResponse);
    return ApiResponse.ok(session);
  }

  /** 无需访问令牌即可调用；同时吊销访问令牌与刷新令牌。 */
  @PostMapping("/logout")
  public ApiResponse<Void> logout(HttpServletRequest servletRequest,
      @Valid @RequestBody(required = false) LogoutRequest request,
      HttpServletResponse servletResponse) {
    authService.logout(bearerToken(servletRequest),
        request == null ? null : request.refreshToken(), readMediaCookie(servletRequest));
    clearMediaCookie(servletResponse);
    return ApiResponse.ok();
  }

  /** 读取浏览器回传的媒体令牌 Cookie（登出时用，需要拉黑它的 jti）。 */
  private String readMediaCookie(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return null;
    }
    for (Cookie cookie : cookies) {
      if (MediaSession.COOKIE_NAME.equals(cookie.getName())) {
        return cookie.getValue();
      }
    }
    return null;
  }

  /** 登录/刷新成功后下发媒体令牌 Cookie，供 <img>/<video> 这类无自定义头的请求鉴权。 */
  private void writeMediaCookie(Map<String, Object> session, HttpServletRequest request,
      HttpServletResponse response) {
    // 媒体令牌只走 HttpOnly Cookie：同时留在响应体里就等于把它交给 JS，
    // XSS 一旦发生就能凭空拿到一个 12 小时可读媒体的凭证。
    Object mediaToken = session.remove("mediaToken");
    if (!(mediaToken instanceof String token) || token.isBlank()) {
      return;
    }
    long maxAge = Math.max(60L, authProperties.getMediaTokenHours() * 3600L);
    ResponseCookie cookie = ResponseCookie.from(MediaSession.COOKIE_NAME, token)
        .httpOnly(true)
        .secure(isHttps(request))
        .path("/")
        .sameSite("Lax")
        .maxAge(Duration.ofSeconds(maxAge))
        .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  private void clearMediaCookie(HttpServletResponse response) {
    ResponseCookie cookie = ResponseCookie.from(MediaSession.COOKIE_NAME, "")
        .httpOnly(true)
        .path("/")
        .sameSite("Lax")
        .maxAge(Duration.ZERO)
        .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  /** 直连 https，或部署在可信反向代理之后并声明了 X-Forwarded-Proto 时，Cookie 才加 Secure。 */
  private boolean isHttps(HttpServletRequest request) {
    if (request.isSecure()) {
      return true;
    }
    String forwarded = request.getHeader("X-Forwarded-Proto");
    return forwarded != null && forwarded.toLowerCase().contains("https");
  }

  private String bearerToken(HttpServletRequest request) {
    String header = request.getHeader("Authorization");
    if (header != null && header.startsWith("Bearer ")) {
      return header.substring(7).trim();
    }
    return null;
  }

  /**
   * 默认只使用 TCP 连接的对端地址。只有部署在可信反向代理之后并显式开启配置时，
   * 才解析转发头，防止攻击者伪造 X-Forwarded-For 绕过登录限流。
   */
  private String clientIp(HttpServletRequest request) {
    if (authProperties.isTrustForwardedHeaders()) {
      String forwarded = request.getHeader("X-Forwarded-For");
      if (forwarded != null && !forwarded.isBlank()) {
        return forwarded.split(",")[0].trim();
      }
      String realIp = request.getHeader("X-Real-IP");
      if (realIp != null && !realIp.isBlank()) {
        return realIp.trim();
      }
    }
    return request.getRemoteAddr();
  }

  public record LoginRequest(@NotBlank(message = "请输入企业工号") String employeeNo,
                             @NotBlank(message = "请输入密码") String password) {
  }

  public record RegisterRequest(@NotBlank(message = "请输入姓名") String name,
                                @NotBlank(message = "请输入企业工号") String employeeNo,
                                @NotBlank(message = "请输入密码") String password,
                                Long departmentId,
                                String jobTitle,
                                String email,
                                String phone) {
  }

  public record RefreshTokenRequest(@NotBlank(message = "缺少刷新令牌") String refreshToken) {
  }

  public record LogoutRequest(String refreshToken) {
  }

  public record ChangePasswordRequest(@NotBlank String oldPassword,
                                      @NotBlank String newPassword) {
  }
}
