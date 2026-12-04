package com.joker.emp.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joker.emp.common.BizException;
import com.joker.emp.common.Numbers;
import com.joker.emp.common.PageResult;
import com.joker.emp.entity.Department;
import com.joker.emp.entity.SysUser;
import com.joker.emp.mapper.DepartmentMapper;
import com.joker.emp.mapper.SysUserMapper;
import com.joker.emp.security.AuthContext;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

  private static final Set<String> GENDERS = Set.of("男", "女", "其他");
  private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
  private static final Pattern EMAIL_PATTERN =
      Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
  private static final int MIN_PASSWORD_LENGTH = 6;
  /** 一次性口令长度：管理员口头/工单转达给员工，够长又不用抄太长。 */
  private static final int TEMP_PASSWORD_LENGTH = 10;
  /** 去掉了 0/O/1/l/I 这类容易抄错的字符，避免"密码没错但就是登不上"。 */
  private static final String TEMP_PASSWORD_ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  private static final SecureRandom TEMP_PASSWORD_RANDOM = new SecureRandom();

  private final SysUserMapper userMapper;
  private final DepartmentMapper departmentMapper;
  private final PasswordEncoder passwordEncoder;
  private final OperationLogService logService;

  public UserService(SysUserMapper userMapper, DepartmentMapper departmentMapper,
      PasswordEncoder passwordEncoder, OperationLogService logService) {
    this.userMapper = userMapper;
    this.departmentMapper = departmentMapper;
    this.passwordEncoder = passwordEncoder;
    this.logService = logService;
  }

  public PageResult<Map<String, Object>> page(long page, long size, String keyword,
      Long departmentId, Integer status, Integer role) {
    IPage<SysUser> result = userMapper.selectPage(new Page<>(page, size),
        Wrappers.<SysUser>lambdaQuery()
            .eq(role != null, SysUser::getRole, role)
            .eq(departmentId != null, SysUser::getDepartmentId, departmentId)
            .eq(status != null, SysUser::getAccountStatus, status)
            .and(keyword != null && !keyword.isBlank(), w -> w
                .like(SysUser::getName, keyword)
                .or().like(SysUser::getEmployeeNo, keyword)
                .or().like(SysUser::getPhone, keyword)
                .or().like(SysUser::getEmail, keyword))
            // 管理员（role=2）固定排在列表最前，方便在用户列表中优先看到 admin
            .orderByDesc(SysUser::getRole)
            .orderByAsc(SysUser::getId));

    List<SysUser> users = result.getRecords();
    Map<Long, Department> departments = departmentMapper.selectList(null).stream()
        .collect(Collectors.toMap(Department::getId, Function.identity()));
    Map<Long, Map<String, Object>> profiles = new HashMap<>();
    if (!users.isEmpty()) {
      profiles = userMapper.selectLearnerProfiles(
              users.stream().map(SysUser::getId).toList()).stream()
          .collect(Collectors.toMap(m -> Numbers.toLong(m.get("userId")), m -> m));
    }

    List<Map<String, Object>> records = new ArrayList<>();
    for (SysUser user : users) {
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("id", user.getId());
      item.put("employeeNo", user.getEmployeeNo());
      item.put("name", user.getName());
      item.put("departmentId", user.getDepartmentId());
      Department dept = user.getDepartmentId() == null ? null : departments.get(user.getDepartmentId());
      item.put("department", dept == null ? null : dept.getName());
      item.put("jobTitle", user.getJobTitle());
      item.put("avatarUrl", user.getAvatarUrl());
      item.put("phone", user.getPhone());
      item.put("email", user.getEmail());
      item.put("role", user.getRole());
      item.put("accountStatus", user.getAccountStatus());
      item.put("lastActiveAt", user.getLastActiveAt());
      item.put("createdAt", user.getCreatedAt());

      Map<String, Object> profile = profiles.get(user.getId());
      item.put("learningHours", profile == null ? 0 : profile.get("learningHours"));
      item.put("completedCourses", profile == null ? 0 : profile.get("completedCourses"));
      item.put("certificateCount", profile == null ? 0 : profile.get("certificateCount"));
      records.add(item);
    }
    return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(), records);
  }

  public Map<String, Object> detail(Long id) {
    SysUser user = userMapper.selectById(id);
    if (user == null) {
      throw BizException.notFound("用户不存在");
    }
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", user.getId());
    item.put("employeeNo", user.getEmployeeNo());
    item.put("name", user.getName());
    item.put("departmentId", user.getDepartmentId());
    Department dept = user.getDepartmentId() == null ? null : departmentMapper.selectById(user.getDepartmentId());
    item.put("department", dept == null ? null : dept.getName());
    item.put("jobTitle", user.getJobTitle());
    item.put("avatarUrl", user.getAvatarUrl());
    item.put("gender", user.getGender());
    item.put("age", user.getAge());
    item.put("phone", user.getPhone());
    item.put("email", user.getEmail());
    item.put("role", user.getRole());
    item.put("accountStatus", user.getAccountStatus());
    item.put("lastActiveAt", user.getLastActiveAt());
    item.put("createdAt", user.getCreatedAt());
    Map<String, Object> profile = userMapper.selectLearnerProfile(id);
    if (profile != null) {
      profile.forEach((k, v) -> {
        if (!"userId".equals(k)) {
          item.put(k, v);
        }
      });
    }
    return item;
  }

  @Transactional
  public Map<String, Object> create(SysUser request, String rawPassword) {
    if (request.getEmployeeNo() == null || request.getEmployeeNo().isBlank()) {
      throw new BizException("工号不能为空");
    }
    long exists = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
        .eq(SysUser::getEmployeeNo, request.getEmployeeNo().trim()));
    if (exists > 0) {
      throw new BizException(409, "该工号已存在");
    }
    request.setId(null);
    request.setEmployeeNo(request.getEmployeeNo().trim());
    // 建号一律由服务器生成一次性口令，并把 must_change_password 置 1。
    // 允许调用方自带口令（接口层面仍可能被直接调用）等于给了一条"口令已知且永不强改"的旁路，
    // 正好绕开这套机制，所以 rawPassword 只作为历史参数保留，不再采纳。
    String initialPassword = newTempPassword();
    request.setPasswordHash(passwordEncoder.encode(initialPassword));
    request.setRole(request.getRole() == null ? 1 : request.getRole());
    request.setAccountStatus(request.getAccountStatus() == null ? 1 : request.getAccountStatus());
    request.setMustChangePassword(1);
    validateRoleAndStatus(request.getRole(), request.getAccountStatus());
    if (request.getLastActiveAt() == null) {
      request.setLastActiveAt(LocalDateTime.now());
    }
    userMapper.insert(request);
    logService.record("user", "新增用户 " + request.getName(), "user", request.getId());
    Map<String, Object> created = detail(request.getId());
    // 明文口令只在这一次响应里出现（管理员转达给员工），库里只留哈希。
    created.put("initialPassword", initialPassword);
    created.put("mustChangePassword", true);
    return created;
  }

  @Transactional
  public Map<String, Object> update(Long id, SysUser request) {
    SysUser exists = userMapper.selectById(id);
    if (exists == null) {
      throw BizException.notFound("用户不存在");
    }
    if (request.getEmployeeNo() != null && !request.getEmployeeNo().isBlank()
        && !request.getEmployeeNo().equals(exists.getEmployeeNo())) {
      long count = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
          .eq(SysUser::getEmployeeNo, request.getEmployeeNo().trim())
          .ne(SysUser::getId, id));
      if (count > 0) {
        throw new BizException(409, "该工号已被占用");
      }
      exists.setEmployeeNo(request.getEmployeeNo().trim());
    }
    if (request.getName() != null) exists.setName(request.getName());
    if (request.getDepartmentId() != null) exists.setDepartmentId(request.getDepartmentId());
    if (request.getJobTitle() != null) exists.setJobTitle(request.getJobTitle());
    if (request.getAvatarUrl() != null) exists.setAvatarUrl(request.getAvatarUrl());
    if (request.getPhone() != null) exists.setPhone(request.getPhone());
    if (request.getEmail() != null) exists.setEmail(request.getEmail());
    validateRoleAndStatus(request.getRole(), request.getAccountStatus());
    assertRoleAndStatusChangeAllowed(exists, request.getRole(), request.getAccountStatus());
    if (request.getRole() != null) exists.setRole(request.getRole());
    if (request.getAccountStatus() != null) exists.setAccountStatus(request.getAccountStatus());
    // 整行回写会把并发请求刚改的字段（角色、状态、口令哈希）盖回读出来的旧值。
    userMapper.updateById(exists);
    logService.record("user", "更新用户 " + exists.getName(), "user", id);
    return detail(id);
  }

  @Transactional
  public void remove(Long id) {
    SysUser exists = userMapper.selectById(id);
    if (exists == null) {
      throw BizException.notFound("用户不存在");
    }
    if (AuthContext.userId().equals(id)) {
      throw new BizException("不能删除当前登录账号");
    }
    // 逻辑删除不会释放 uk_user_employee_no：工号不腾出来，以后同一个工号（离职再入职、
    // 或录错后重建）新建时只会撞唯一键并被翻译成「数据约束校验失败」。
    SysUser release = new SysUser();
    release.setId(id);
    release.setEmployeeNo(releaseEmployeeNo(exists.getEmployeeNo(), id));
    userMapper.updateById(release);
    userMapper.deleteById(id);
    logService.record("user", "删除用户 " + exists.getName(), "user", id);
  }

  /** 释放软删行的工号：「原工号#d{id}」，保留追溯线索且不占用唯一索引（列宽 32）。 */
  private String releaseEmployeeNo(String employeeNo, Long id) {
    if (employeeNo == null || employeeNo.isBlank()) {
      return "DELETED-" + id;
    }
    String suffix = "#d" + id;
    int max = 32;
    return employeeNo.length() + suffix.length() <= max
        ? employeeNo + suffix : employeeNo.substring(0, max - suffix.length()) + suffix;
  }

  @Transactional
  public void updateStatus(Long id, Integer accountStatus) {
    SysUser exists = userMapper.selectById(id);
    if (exists == null) {
      throw BizException.notFound("用户不存在");
    }
    if (accountStatus == null || (accountStatus != 1 && accountStatus != 2)) {
      throw new BizException("账号状态只能是 1 正常 / 2 停用");
    }
    // 停用自己会立刻把自己锁在门外（下次请求就被拦截器 401），这里直接挡掉。
    if (Integer.valueOf(2).equals(accountStatus) && AuthContext.userId().equals(id)) {
      throw new BizException("不能停用当前登录账号");
    }
    assertRoleAndStatusChangeAllowed(exists, null, accountStatus);
    SysUser update = new SysUser();
    update.setId(id);
    update.setAccountStatus(accountStatus);
    userMapper.updateById(update);
    logService.record("user", (accountStatus == 1 ? "启用" : "停用") + "用户 " + exists.getName(),
        "user", id);
  }

  /**
   * 重置口令：一律发一次性随机口令，并强制对方下次登录改密。
   * 返回的明文只用于本次响应，管理员转达后即失效（对方改密后彻底不可用）。
   */
  @Transactional
  public String resetPassword(Long id, String newPassword) {
    SysUser exists = userMapper.selectById(id);
    if (exists == null) {
      throw BizException.notFound("用户不存在");
    }
    // 重置自己会立刻进入"必须改密"状态，等于把自己踢出所有页面；改自己的密码请走个人中心。
    if (AuthContext.userId() != null && AuthContext.userId().equals(id)) {
      throw new BizException("不能重置自己的密码，请在「个人中心 › 安全设置」里修改");
    }
    // 重置只发一次性口令（newPassword 不再采纳）：允许管理员指定一个"永久可用"的口令，
    // 等于绕开强制改密，也会让旧口令在工单里继续流通。
    String raw = newTempPassword();
    SysUser update = new SysUser();
    update.setId(id);
    update.setPasswordHash(passwordEncoder.encode(raw));
    update.setMustChangePassword(1);
    userMapper.updateById(update);
    logService.record("user", "重置用户 " + exists.getName() + " 的密码", "user", id);
    return raw;
  }

  /** 生成一次性口令：10 位大小写字母 + 数字，避开易混字符。 */
  private String newTempPassword() {
    StringBuilder builder = new StringBuilder(TEMP_PASSWORD_LENGTH);
    for (int i = 0; i < TEMP_PASSWORD_LENGTH; i++) {
      builder.append(TEMP_PASSWORD_ALPHABET.charAt(
          TEMP_PASSWORD_RANDOM.nextInt(TEMP_PASSWORD_ALPHABET.length())));
    }
    return builder.toString();
  }

  /**
   * 角色/账号状态只能取约定值：写坏会让账号"能登录却查不到"，比直接报错更难收拾。
   */
  private void validateRoleAndStatus(Integer role, Integer accountStatus) {
    if (role != null && role != 1 && role != 2) {
      throw new BizException("角色只能是 1 学员 / 2 管理员");
    }
    if (accountStatus != null && accountStatus != 1 && accountStatus != 2) {
      throw new BizException("账号状态只能是 1 正常 / 2 停用");
    }
  }

  /**
   * 改角色/停用账号的两道闸：不能把自己降级或停用（人还在页面上，下一次请求就被踢），
   * 也不能把系统里最后一个启用的管理员降级或停用（之后没人能进管理端）。
   * update 与 updateStatus 两个入口都走这里，避免只堵一个口子。
   */
  private void assertRoleAndStatusChangeAllowed(SysUser target, Integer newRole, Integer newStatus) {
    boolean roleChanging = newRole != null && !newRole.equals(target.getRole());
    boolean statusChanging = newStatus != null && !newStatus.equals(target.getAccountStatus());
    if (!roleChanging && !statusChanging) {
      return;
    }
    if (AuthContext.userId() != null && AuthContext.userId().equals(target.getId())) {
      throw new BizException("不能修改自己的角色或账号状态，请让其他管理员操作");
    }
    boolean wasActiveAdmin = Integer.valueOf(2).equals(target.getRole())
        && Integer.valueOf(1).equals(target.getAccountStatus());
    boolean stillActiveAdmin = (newRole == null ? Integer.valueOf(2) : newRole) == 2
        && (newStatus == null ? Integer.valueOf(1) : newStatus) == 1;
    if (!wasActiveAdmin || stillActiveAdmin) {
      return;
    }
    long remaining = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
        .eq(SysUser::getRole, 2)
        .eq(SysUser::getAccountStatus, 1)
        .ne(SysUser::getId, target.getId()));
    if (remaining == 0) {
      throw new BizException("系统至少需要保留一个启用的管理员账号");
    }
  }

  @Transactional
  public Map<String, Object> updateProfile(String name, String gender, Integer age,
      String phone, String email, String jobTitle, String avatarUrl) {
    Long userId = AuthContext.userId();
    SysUser user = userMapper.selectById(userId);
    if (user == null) {
      throw BizException.notFound("用户不存在");
    }
    if (name != null && (name.isBlank() || name.length() > 64)) {
      throw new BizException("姓名不能为空且不超过 64 个字符");
    }
    if (gender != null && !gender.isBlank() && !GENDERS.contains(gender)) {
      throw new BizException("性别只能是 男 / 女 / 其他");
    }
    if (age != null && (age < 0 || age > 150)) {
      throw new BizException("年龄需要在 0 到 150 之间");
    }
    if (phone != null && !phone.isBlank() && !PHONE_PATTERN.matcher(phone).matches()) {
      throw new BizException("手机号格式不正确");
    }
    if (email != null && !email.isBlank()) {
      if (email.length() > 128 || !EMAIL_PATTERN.matcher(email).matches()) {
        throw new BizException("邮箱格式不正确");
      }
    }
    if (jobTitle != null && jobTitle.length() > 64) {
      throw new BizException("职位不超过 64 个字符");
    }
    userMapper.update(null, Wrappers.<SysUser>lambdaUpdate()
        .eq(SysUser::getId, userId)
        .set(name != null && !name.isBlank(), SysUser::getName, name)
        // 只更新请求里真正出现的字段：局部提交（例如只改头像）不能把其余字段写成 NULL。
        .set(gender != null, SysUser::getGender, gender == null || gender.isBlank() ? null : gender)
        .set(age != null, SysUser::getAge, age)
        .set(phone != null, SysUser::getPhone, phone == null || phone.isBlank() ? null : phone)
        .set(email != null, SysUser::getEmail, email == null || email.isBlank() ? null : email)
        .set(jobTitle != null, SysUser::getJobTitle, jobTitle)
        .set(avatarUrl != null, SysUser::getAvatarUrl, avatarUrl));
    return detail(userId);
  }
}
