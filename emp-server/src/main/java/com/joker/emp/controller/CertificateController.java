package com.joker.emp.controller;

import com.joker.emp.common.ApiResponse;
import com.joker.emp.security.AuthProperties;
import com.joker.emp.security.LoginRateLimiter;
import com.joker.emp.service.CertificateService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/certificates")
public class CertificateController {

  private final CertificateService certificateService;
  private final LoginRateLimiter rateLimiter;
  private final AuthProperties authProperties;

  public CertificateController(CertificateService certificateService,
      LoginRateLimiter rateLimiter, AuthProperties authProperties) {
    this.certificateService = certificateService;
    this.rateLimiter = rateLimiter;
    this.authProperties = authProperties;
  }

  @GetMapping("/my")
  public ApiResponse<List<Map<String, Object>>> my() {
    return ApiResponse.ok(certificateService.myCertificates());
  }

  /** 证书验真，公开访问（无需登录），因此按 IP 限流。 */
  @GetMapping("/verify/{serial}")
  public ApiResponse<Map<String, Object>> verify(@PathVariable String serial,
      HttpServletRequest request) {
    rateLimiter.checkCertificateVerifyAllowed(clientIp(request));
    return ApiResponse.ok(certificateService.verify(serial));
  }

  /**
   * 与登录限流同口径：默认只信 TCP 对端地址，部署在可信反代之后才解析转发头，
   * 否则攻击者伪造 X-Forwarded-For 就能绕过限流。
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
}