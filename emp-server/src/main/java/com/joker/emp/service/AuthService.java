package com.joker.emp.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joker.emp.common.BizException;
import com.joker.emp.entity.Department;
import com.joker.emp.entity.SysUser;
import com.joker.emp.mapper.DepartmentMapper;
import com.joker.emp.mapper.SysUserMapper;
import com.joker.emp.security.AuthContext;
import com.joker.emp.security.AuthProperties;
import com.joker.emp.security.AuthTokenStore;
import com.joker.emp.security.AuthUser;
import com.joker.emp.security.CredentialFingerprint;
import com.joker.emp.security.JwtService;
import com.joker.emp.security.LoginRateLimiter;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AuthService {

  private final SysUserMapper userMapper;
  private final DepartmentMapper departmentMapper;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final AuthTokenStore tokenStore;
  private final LoginRateLimiter rateLimiter;
  private final AuthProperties authProperties;

  public AuthService(SysUserMapper userMapper, DepartmentMapper departmentMapper,
      PasswordEncoder passwordEncoder, JwtService jwtService, AuthTokenStore tokenStore,
      LoginRateLimiter rateLimiter, AuthProperties authProperties) {
    this.userMapper = userMapper;
    this.departmentMapper = departmentMapper;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.tokenStore = tokenStore;
    this.rateLimiter = rateLimiter;
    this.authProperties = authProperties;
  }

  public Map<String, Object> login(String employeeNo, String password, String ip) {
// IP 超预算直接 429，工号和工号+IP 只查余量，口令对的不牵连
    boolean budgetLeft = rateLimiter.checkLoginBudget(employeeNo, ip);

    SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
        .eq(SysUser::getEmployeeNo, employeeNo)
        .last("LIMIT 1"));
    if (user == null || matches(user, password)) {
      rateLimiter.recordLoginFailure(employeeNo, ip);
      if (!budgetLeft) {
// 已经超预算还在猜，直接 429，不再暗示口令对错
        throw BizException.tooManyRequests("该工号登录失败次数过多，请稍后再试");
      }
      throw BizException.unauthorized("工号或密码错误");
    }
    if (user.getAccountStatus() != null && user.getAccountStatus() == 2) {
      throw BizException.forbidden("账号已被停用，请联系管理员");
    }

    Map<String, Object> session;
    if (budgetLeft) {
      rateLimiter.resetLoginFailures(employeeNo, ip);
      touch(user);
      session = issueSession(user);
    } else {
// 口令对但失败次数已超预算，强制改密后放行
      log.warn("Login budget exhausted but password verified, forcing password reset: {}",
          employeeNo);
      SysUser forceReset = new SysUser();
      forceReset.setId(user.getId());
      forceReset.setMustChangePassword(1);
      userMapper.updateById(forceReset);
      user.setMustChangePassword(1);
      rateLimiter.resetLoginFailures(employeeNo, ip);
      touch(user);
      session = issueSession(user);
      session.put("securityNotice",
          "该账号最近登录失败次数过多，为保护账号已要求你重新设置密码");
    }
    return session;
  }

/** 用一次性刷新令牌换新的一对令牌，账号停用或改密后旧令牌失效 */
  public Map<String, Object> refresh(String refreshToken) {
    AuthTokenStore.RefreshSession session = tokenStore.consumeRefreshToken(refreshToken);
    if (session == null) {
      throw BizException.unauthorized("登录状态已失效，请重新登录");
    }
    SysUser user = userMapper.selectById(session.userId());
    if (user == null) {
      throw BizException.unauthorized("账号不存在，请重新登录");
    }
    if (user.getAccountStatus() != null && user.getAccountStatus() == 2) {
      throw BizException.unauthorized("账号已被停用，请联系管理员");
    }
    String fingerprint = CredentialFingerprint.of(user.getId(), user.getPasswordHash());
    if (!fingerprint.equals(session.credentialFingerprint())) {
      throw BizException.unauthorized("登录状态已失效，请重新登录");
    }
// 临时口令不给续期，否则改密要求能被无限延长
    if (Integer.valueOf(1).equals(user.getMustChangePassword())) {
      throw BizException.unauthorized("请先修改初始密码，再继续使用系统");
    }

    touch(user);
    return issueSession(user);
  }

/** 登出：吊销刷新令牌和媒体令牌，访问令牌进黑名单 */
  public void logout(String accessToken, String refreshToken, String mediaToken) {
    tokenStore.revokeRefreshToken(refreshToken);
    blacklist(mediaToken);
    if (accessToken == null || accessToken.isBlank()) {
      return;
    }
    blacklist(accessToken);
  }

/** 把令牌 jti 拉黑到它自己过期为止 */
  private void blacklist(String token) {
    if (token == null || token.isBlank()) {
      return;
    }
    try {
      JwtService.ParsedAccessToken parsed = jwtService.parseAnyToken(token);
      long remaining = parsed.expiresAt().getEpochSecond() - Instant.now().getEpochSecond();
      tokenStore.blacklistAccessToken(parsed.jti(), Math.max(1, remaining));
    } catch (IllegalArgumentException ignored) {
// 令牌过期或无效就不用拉黑了，刷新令牌照样吊销
    }
  }

  @Transactional
  public Map<String, Object> register(String name, String employeeNo, String password,
      Long departmentId, String jobTitle, String email, String phone, String ip) {
    rateLimiter.checkRegisterAllowed(ip);
    if (employeeNo == null || employeeNo.isBlank()) {
      throw new BizException("请输入企业工号");
    }
    Long exists = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
        .eq(SysUser::getEmployeeNo, employeeNo.trim()));
    if (exists != null && exists > 0) {
      throw new BizException(409, "该工号已注册");
    }
    if (password == null || password.length() < 6) {
      throw new BizException("密码至少需要 6 位");
    }
    SysUser user = new SysUser();
    user.setName(name);
    user.setEmployeeNo(employeeNo.trim());
    user.setPasswordHash(passwordEncoder.encode(password));
    user.setDepartmentId(departmentId);
    user.setJobTitle(jobTitle);
    user.setEmail(email);
    user.setPhone(phone);
    user.setRole(1);
    user.setAccountStatus(1);
    user.setLastActiveAt(LocalDateTime.now());
    userMapper.insert(user);
    return toSafeUser(user);
  }

  public Map<String, Object> me() {
    AuthUser current = AuthContext.require();
    SysUser user = userMapper.selectById(current.id());
    if (user == null) {
      throw BizException.unauthorized("账号不存在");
    }
    Map<String, Object> result = new LinkedHashMap<>(toSafeUser(user));
    Map<String, Object> profile = userMapper.selectLearnerProfile(user.getId());
    if (profile != null) {
      result.put("learningHours", profile.get("learningHours"));
      result.put("completedCourses", profile.get("completedCourses"));
      result.put("certificateCount", profile.get("certificateCount"));
    }
    return result;
  }

/** 记录新员工读完入职手册，重复调用不改首次完成时间 */
  @Transactional
  public Map<String, Object> completeOnboarding() {
    AuthUser current = AuthContext.require();
    SysUser user = userMapper.selectById(current.id());
    if (user == null) {
      throw BizException.unauthorized("账号不存在");
    }
    if (user.getOnboardingCompletedAt() == null) {
      SysUser update = new SysUser();
      update.setId(user.getId());
      update.setOnboardingCompletedAt(LocalDateTime.now());
      userMapper.updateById(update);
      user.setOnboardingCompletedAt(update.getOnboardingCompletedAt());
    }
    return toSafeUser(user);
  }

/** 改自己的密码：清掉强制改密标记，并换发一套新令牌 */
  @Transactional
  public Map<String, Object> changePassword(String oldPassword, String newPassword) {
    AuthUser current = AuthContext.require();
    SysUser user = userMapper.selectById(current.id());
    if (user == null) {
      throw BizException.unauthorized("账号不存在");
    }
    if (matches(user, oldPassword)) {
      throw new BizException("原密码不正确");
    }
    if (newPassword == null || newPassword.length() < 6) {
      throw new BizException("新密码至少需要 6 位");
    }
    if (newPassword.equals(oldPassword)) {
      throw new BizException("新密码不能与原密码相同");
    }
    String encoded = passwordEncoder.encode(newPassword);
// 带原哈希做条件更新，影响 0 行说明凭据已被别人改过
    int updated = userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
        .eq(SysUser::getId, user.getId())
        .eq(SysUser::getPasswordHash, user.getPasswordHash())
        .set(SysUser::getPasswordHash, encoded)
        .set(SysUser::getMustChangePassword, 0));
    if (updated == 0) {
      throw new BizException(409, "密码刚被其他操作修改，请重新登录后再试");
    }
    user.setPasswordHash(encoded);
    user.setMustChangePassword(0);
    return issueSession(user);
  }

  public boolean matches(SysUser user, String rawPassword) {
    if (rawPassword == null) {
      return true;
    }
    String hash = user.getPasswordHash();
    if (hash == null || hash.isBlank()) {
// 空口令哈希一律不能登录
      return true;
    }
    return !passwordEncoder.matches(rawPassword, hash);
  }

  public Map<String, Object> toSafeUser(SysUser user) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("id", user.getId());
    result.put("employeeNo", user.getEmployeeNo());
    result.put("name", user.getName());
    result.put("departmentId", user.getDepartmentId());
    if (user.getDepartmentId() != null) {
      Department department = departmentMapper.selectById(user.getDepartmentId());
      result.put("department", department == null ? null : department.getName());
    } else {
      result.put("department", null);
    }
    result.put("jobTitle", user.getJobTitle());
    result.put("avatarUrl", user.getAvatarUrl());
    result.put("gender", user.getGender());
    result.put("age", user.getAge());
    result.put("phone", user.getPhone());
    result.put("email", user.getEmail());
    result.put("role", user.getRole());
    result.put("accountStatus", user.getAccountStatus());
    result.put("mustChangePassword", Integer.valueOf(1).equals(user.getMustChangePassword()));
    result.put("lastActiveAt", user.getLastActiveAt());
    result.put("onboardingCompleted", user.getOnboardingCompletedAt() != null);
    result.put("onboardingCompletedAt", user.getOnboardingCompletedAt());
    return result;
  }

  private Map<String, Object> issueSession(SysUser user) {
    AuthUser authUser = new AuthUser(user.getId(), user.getEmployeeNo(), user.getName(),
        user.getRole(), user.getDepartmentId());
    String fingerprint = CredentialFingerprint.of(user.getId(), user.getPasswordHash());
    JwtService.IssuedAccessToken access = jwtService.createAccessToken(authUser, fingerprint);
    JwtService.IssuedAccessToken media = jwtService.createMediaToken(authUser, fingerprint);
    String refreshToken = tokenStore.createRefreshToken(user.getId(), fingerprint);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("token", access.token());
    result.put("tokenType", "Bearer");
    result.put("expiresIn", access.expiresInSeconds());
    result.put("mediaToken", media.token());
    result.put("mediaExpiresIn", media.expiresInSeconds());
    result.put("refreshToken", refreshToken);
    result.put("refreshExpiresIn", tokenStore.getRefreshExpireSeconds());
    result.put("user", toSafeUser(user));
    return result;
  }

/** 只写活跃时间这一列，整行回写会盖掉别人刚改的字段 */
  private void touch(SysUser user) {
    LocalDateTime now = LocalDateTime.now();
    user.setLastActiveAt(now);
    userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
        .eq(SysUser::getId, user.getId())
        .set(SysUser::getLastActiveAt, now));
  }
}
