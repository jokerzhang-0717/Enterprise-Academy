package com.joker.emp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.joker.emp.common.ApiResponse;
import com.joker.emp.controller.AuthController;
import com.joker.emp.controller.FileController;
import com.joker.emp.entity.SysUser;
import com.joker.emp.mapper.SysUserMapper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.jetbrains.annotations.NotNull;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {

  private final JwtService jwtService;
  private final AuthTokenStore tokenStore;
  private final SysUserMapper userMapper;
  private final ObjectMapper objectMapper;

  public AuthInterceptor(JwtService jwtService, AuthTokenStore tokenStore,
      SysUserMapper userMapper, ObjectMapper objectMapper) {
    this.jwtService = jwtService;
    this.tokenStore = tokenStore;
    this.userMapper = userMapper;
    this.objectMapper = objectMapper;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, @NotNull HttpServletResponse response, @NotNull Object handler)
      throws Exception {
    if (HttpMethod.OPTIONS.matches(request.getMethod())) {
      return true;
    }

    String token = resolveToken(request);
    boolean mediaRequest = isMediaRequest(request);
    if ((token == null || token.isBlank()) && mediaRequest) {
      token = readMediaCookie(request);
    }
    if (token == null || token.isBlank()) {
      writeError(response, 401, "请先登录");
      return false;
    }

    JwtService.ParsedAccessToken parsed;
    try {
      parsed = mediaRequest ? parseMediaOrAccess(token) : jwtService.parseAccessToken(token);
    } catch (IllegalArgumentException ex) {
      writeError(response, 401, ex.getMessage());
      return false;
    }

    if (tokenStore.isAccessTokenRevoked(parsed.jti())) {
      writeError(response, 401, "登录状态已失效，请重新登录");
      return false;
    }

// 每次都以数据库为准，停用和改角色立刻生效
    SysUser account = userMapper.selectById(parsed.user().id());
    if (account == null) {
      writeError(response, 401, "账号不存在，请重新登录");
      return false;
    }
    if (account.getAccountStatus() != null && account.getAccountStatus() == 2) {
      writeError(response, 401, "账号已被停用，请联系管理员");
      return false;
    }
    String fingerprint = CredentialFingerprint.of(account.getId(), account.getPasswordHash());
    if (!fingerprint.equals(parsed.credentialFingerprint())) {
      writeError(response, 401, "登录状态已失效，请重新登录");
      return false;
    }

    AuthUser user = new AuthUser(account.getId(), account.getEmployeeNo(), account.getName(),
        account.getRole(), account.getDepartmentId());
    AuthContext.set(user);

// 临时口令只能改密、读自己信息、登出和看装饰图片，其余一律拦下
    if (Integer.valueOf(1).equals(account.getMustChangePassword()) && !isTempPasswordReachable(request, handler)) {
      AuthContext.clear();
      writeError(response, 403, "请先修改初始密码后再使用系统");
      return false;
    }

    if (handler instanceof HandlerMethod method) {
      boolean adminOnly = method.hasMethodAnnotation(AdminOnly.class)
          || method.getBeanType().isAnnotationPresent(AdminOnly.class);
      if (adminOnly && !user.isAdmin()) {
// false 时 afterCompletion 不跑，要自己清上下文
        AuthContext.clear();
        writeError(response, 403, "需要管理员权限");
        return false;
      }
    }
    return true;
  }

  @Override
  public void afterCompletion(@NotNull HttpServletRequest request, @NotNull HttpServletResponse response, @NotNull Object handler,
                              Exception ex) {
    AuthContext.clear();
  }

/** 只认 Authorization: Bearer <token> */
  private String resolveToken(HttpServletRequest request) {
    String header = request.getHeader("Authorization");
    if (header != null && header.startsWith("Bearer ")) {
      return header.substring(7).trim();
    }
    return null;
  }

/** img、video 带不了 Authorization 头，媒体路径改用 Cookie */
  private boolean isMediaRequest(HttpServletRequest request) {
    String uri = request.getRequestURI();
    return uri != null && uri.contains("/files/view/");
  }

/** 必须改密的账号还能访问哪些接口：改密、读自己、登出、装饰图片 */
  private boolean isTempPasswordReachable(HttpServletRequest request, Object handler) {
    if (!(handler instanceof HandlerMethod method)) {
      return false;
    }
    if (method.getBeanType() == FileController.class && "view".equals(method.getMethod().getName())) {
      return isDecorativeMedia(request.getRequestURI());
    }
    if (method.getBeanType() == AuthController.class) {
      String name = method.getMethod().getName();
      return "changePassword".equals(name) || "me".equals(name) || "logout".equals(name);
    }
    return false;
  }

/** 改密前只放行头像和封面这类装饰图片 */
  private boolean isDecorativeMedia(String uri) {
    if (uri == null) {
      return false;
    }
    int index = uri.indexOf("/files/view/");
    if (index < 0) {
      return false;
    }
    String objectName = uri.substring(index + "/files/view/".length()).toLowerCase(Locale.ROOT);
    if (objectName.startsWith("avatar/") || objectName.contains("/avatar/")) {
      return true;
    }
    int slash = objectName.lastIndexOf('/');
    String fileName = slash < 0 ? objectName : objectName.substring(slash + 1);
    return fileName.startsWith("cover") || objectName.contains("/cover/");
  }

  private String readMediaCookie(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return null;
    }
    for (Cookie cookie : cookies) {
      if (MediaSession.COOKIE_NAME.equals(cookie.getName())) {
        String value = cookie.getValue();
        return value == null || value.isBlank() ? null : value.trim();
      }
    }
    return null;
  }

/** 媒体路径两种令牌都收：Cookie 里的，或带头的访问令牌 */
  private JwtService.ParsedAccessToken parseMediaOrAccess(String token) {
    try {
      return jwtService.parseMediaToken(token);
    } catch (IllegalArgumentException ex) {
      try {
        return jwtService.parseAccessToken(token);
      } catch (IllegalArgumentException ignore) {
        throw ex;
      }
    }
  }

  private void writeError(HttpServletResponse response, int code, String message) throws Exception {
    response.setStatus(code);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType("application/json;charset=UTF-8");
    response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.fail(code, message)));
  }
}
