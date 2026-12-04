package com.joker.emp.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joker.emp.common.BizException;
import com.joker.emp.common.Numbers;
import com.joker.emp.common.PageResult;
import com.joker.emp.entity.CertificateIssue;
import com.joker.emp.entity.CertificateTemplate;
import com.joker.emp.entity.SysUser;
import com.joker.emp.mapper.CertificateIssueMapper;
import com.joker.emp.mapper.CertificateTemplateMapper;
import com.joker.emp.mapper.SysUserMapper;
import com.joker.emp.security.AuthContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CertificateService {

  private final CertificateIssueMapper issueMapper;
  private final CertificateTemplateMapper templateMapper;
  private final SysUserMapper userMapper;
  private final OperationLogService logService;

  public CertificateService(CertificateIssueMapper issueMapper,
      CertificateTemplateMapper templateMapper, SysUserMapper userMapper,
      OperationLogService logService) {
    this.issueMapper = issueMapper;
    this.templateMapper = templateMapper;
    this.userMapper = userMapper;
    this.logService = logService;
  }

  public PageResult<Map<String, Object>> page(long page, long size, Integer status,
      String keyword) {
    IPage<Map<String, Object>> result = issueMapper.selectAdminPage(new Page<>(page, size),
        status, keyword);
    for (Map<String, Object> row : result.getRecords()) {
      row.put("statusLabel", statusText(row.get("status")));
    }
    return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(),
        result.getRecords());
  }

  public List<Map<String, Object>> myCertificates() {
    return issueMapper.selectMyCertificates(AuthContext.userId()).stream()
        .peek(row -> row.put("statusLabel", "已发放"))
        .toList();
  }

  public Map<String, Object> detail(Long id) {
    CertificateIssue issue = requireIssue(id);
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", issue.getId());
    item.put("templateId", issue.getTemplateId());
    item.put("userId", issue.getUserId());
    item.put("serialNumber", issue.getSerialNumber());
    item.put("issueDate", issue.getIssueDate());
    item.put("expireDate", issue.getExpireDate());
    item.put("validityLabel", issue.getValidityLabel());
    item.put("status", issue.getStatus());
    item.put("statusLabel", statusText(issue.getStatus()));
    item.put("blockchainHash", issue.getBlockchainHash());
    item.put("issuedBy", issue.getIssuedBy());
    CertificateTemplate template = templateMapper.selectById(issue.getTemplateId());
    item.put("template", template == null ? null : toTemplateItem(template));
    SysUser user = userMapper.selectById(issue.getUserId());
    if (user != null) {
      item.put("userName", user.getName());
      item.put("employeeNo", user.getEmployeeNo());
    }
    return item;
  }

  @Transactional
  public Map<String, Object> createIssue(IssueSaveRequest request) {
    if (request.templateId() == null || request.userId() == null) {
      throw new BizException("请选择证书模板与持证人");
    }
    CertificateTemplate template = templateMapper.selectById(request.templateId());
    if (template == null) {
      throw BizException.notFound("证书模板不存在");
    }
    if (userMapper.selectById(request.userId()) == null) {
      throw BizException.notFound("持证人不存在");
    }
    String serial = request.serialNumber() == null || request.serialNumber().isBlank()
        ? generateSerial(template) : request.serialNumber().trim();
    long duplicate = issueMapper.selectCount(Wrappers.<CertificateIssue>lambdaQuery()
        .eq(CertificateIssue::getSerialNumber, serial));
    if (duplicate > 0) {
      throw new BizException(409, "证书编号已存在");
    }
    CertificateIssue issue = new CertificateIssue();
    issue.setTemplateId(request.templateId());
    issue.setUserId(request.userId());
    issue.setSerialNumber(serial);
    issue.setStatus(request.status() == null ? 1 : request.status());
    issue.setIssueDate(request.issueDate() == null ? LocalDate.now() : request.issueDate());
    issue.setExpireDate(request.expireDate() == null
        ? expireDate(issue.getIssueDate(), template.getValidityMonths()) : request.expireDate());
    issue.setValidityLabel(request.validityLabel() == null
        ? validityLabel(issue.getIssueDate(), issue.getExpireDate()) : request.validityLabel());
    issue.setBlockchainHash(request.blockchainHash() == null
        ? randomHash() : request.blockchainHash());
    issue.setIssuedBy(AuthContext.userId());
    issueMapper.insert(issue);
    logService.record("user", "签发证书 " + serial, "certificate", issue.getId());
    return detail(issue.getId());
  }

  @Transactional
  public Map<String, Object> updateIssue(Long id, IssueSaveRequest request) {
    CertificateIssue issue = requireIssue(id);
    if (request.templateId() != null) issue.setTemplateId(request.templateId());
    if (request.userId() != null) issue.setUserId(request.userId());
    if (request.serialNumber() != null && !request.serialNumber().isBlank()) {
      String serial = request.serialNumber().trim();
      // 改编号也要查重，否则撞唯一键只会冒出一句"数据约束校验失败"，管理员看不出原因。
      if (!serial.equals(issue.getSerialNumber())) {
        long duplicate = issueMapper.selectCount(Wrappers.<CertificateIssue>lambdaQuery()
            .eq(CertificateIssue::getSerialNumber, serial)
            .ne(CertificateIssue::getId, id));
        if (duplicate > 0) {
          throw new BizException(409, "证书编号已存在");
        }
      }
      issue.setSerialNumber(serial);
    }
    if (request.issueDate() != null) issue.setIssueDate(request.issueDate());
    if (request.expireDate() != null) issue.setExpireDate(request.expireDate());
    if (request.validityLabel() != null) {
      issue.setValidityLabel(request.validityLabel());
    } else if (request.expireDate() != null || request.issueDate() != null) {
      // 有效期或签发日期变化后同步展示文案，避免出现“已过期但仍显示长期有效”。
      issue.setValidityLabel(validityLabel(issue.getIssueDate(), issue.getExpireDate()));
    }
    // 状态一律走 PUT /admin/certificates/{id}/status：那里有值域校验与发放副作用
    // （记录发放人、补发日期、写"已发放"日志）。这里若跟着落库，会出现"证书直接生效但没发放记录"。
    if (request.blockchainHash() != null) issue.setBlockchainHash(request.blockchainHash());
    issueMapper.updateById(issue);
    logService.record("user", "更新证书 " + issue.getSerialNumber(), "certificate", id);
    return detail(id);
  }

  @Transactional
  public Map<String, Object> updateStatus(Long id, Integer status) {
    if (status == null || status < 1 || status > 3) {
      throw new BizException("证书状态只能是 1 待发放 / 2 已发放 / 3 已撤销");
    }
    CertificateIssue issue = requireIssue(id);
    /*
      撤销是终态：3 → 2 会让一张已经作废的证书重新变成有效证书，
      编号、哈希、签发日全部沿用，学员端与公开核验又都显示"有效"，库里没有任何撤销痕迹。
      真需要补发就重新签发一张新证书。
    */
    if (Integer.valueOf(3).equals(issue.getStatus()) && Integer.valueOf(2).equals(status)) {
      throw new BizException("证书已撤销，不能直接恢复发放；如需补发请重新签发一张新证书");
    }
    if (status == 2) {
      CertificateTemplate template = templateMapper.selectById(issue.getTemplateId());
      if (issue.getIssueDate() == null) {
        issue.setIssueDate(LocalDate.now());
      }
      if (issue.getExpireDate() == null && template != null) {
        issue.setExpireDate(expireDate(issue.getIssueDate(), template.getValidityMonths()));
      }
      if (issue.getExpireDate() != null && issue.getValidityLabel() == null) {
        issue.setValidityLabel(validityLabel(issue.getIssueDate(), issue.getExpireDate()));
      }
      issue.setIssuedBy(AuthContext.userId());
      if (issue.getBlockchainHash() == null) {
        issue.setBlockchainHash(randomHash());
      }
    }
    issue.setStatus(status);
    issueMapper.updateById(issue);
    logService.record("user", statusText(status) + "证书 " + issue.getSerialNumber(),
        "certificate", id);
    return detail(id);
  }

  @Transactional
  public void remove(Long id) {
    CertificateIssue issue = requireIssue(id);
    // 逻辑删除不会释放 uk_cert_serial，编号不腾出来的话以后补发同号证书会直接 400。
    CertificateIssue release = new CertificateIssue();
    release.setId(id);
    release.setSerialNumber(releaseSerial(issue.getSerialNumber(), id));
    issueMapper.updateById(release);
    issueMapper.deleteById(id);
    logService.record("user", "删除证书 " + issue.getSerialNumber(), "certificate", id);
  }

  /** 释放软删行的唯一编号：改成「原编号#d{id}」，既保留追溯线索又不占用唯一索引。 */
  private String releaseSerial(String serial, Long id) {
    if (serial == null || serial.isBlank()) {
      return "DELETED-" + id;
    }
    String suffix = "#d" + id;
    int max = 64;
    return serial.length() + suffix.length() <= max
        ? serial + suffix : serial.substring(0, max - suffix.length()) + suffix;
  }

  public Map<String, Object> verify(String serial) {
    Map<String, Object> certificate = issueMapper.selectBySerial(serial);
    boolean found = certificate != null;
    boolean issued = found && Integer.valueOf(2).equals(certificate.get("status"));
    LocalDate expireDate = found ? toLocalDate(certificate.get("expireDate")) : null;
    // 有效期至 expireDate 当天仍然有效，因此只在“今天晚于到期日”时判定过期。
    boolean expired = issued && expireDate != null && LocalDate.now().isAfter(expireDate);
    boolean valid = issued && !expired;

    String message;
    if (!found) {
      message = "未查询到该证书";
    } else if (Integer.valueOf(3).equals(certificate.get("status"))) {
      message = "证书已撤销";
    } else if (!issued) {
      message = "证书尚未发放";
    } else if (expired) {
      message = "证书已过期（有效期至 " + expireDate + "）";
    } else {
      message = "证书有效";
    }

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("valid", valid);
    result.put("issued", issued);
    result.put("expired", expired);
    result.put("message", message);
    // 只有"真的有效"才回显持证人等公开信息：撤销/未发放的证书连脱敏姓名都不给，
    // 否则一个作废编号也能被拿去拼凑人名与机构。
    result.put("certificate", valid ? publicCertificate(certificate) : minimalCertificate(certificate));
    return result;
  }

  /** 无效/未发放/已撤销时只承认"这个编号存在过"，不提供任何持证信息。 */
  private Map<String, Object> minimalCertificate(Map<String, Object> certificate) {
    if (certificate == null) {
      return null;
    }
    Map<String, Object> safe = new LinkedHashMap<>();
    safe.put("serialNumber", certificate.get("serialNumber"));
    safe.put("status", certificate.get("status"));
    return safe;
  }

  /**
   * 公开核验只回显"证明这张证书是真的"所需的最小信息：
   * 证书名称/等级/颁发机构/有效期 + 脱敏后的持证人。
   * 工号、部门、内部 id、区块链哈希等一律不外泄（此接口无需登录即可访问）。
   */
  private Map<String, Object> publicCertificate(Map<String, Object> certificate) {
    if (certificate == null) {
      return null;
    }
    Map<String, Object> safe = new LinkedHashMap<>();
    safe.put("serialNumber", certificate.get("serialNumber"));
    safe.put("templateTitle", certificate.get("templateTitle"));
    safe.put("levelLabel", certificate.get("levelLabel"));
    safe.put("category", certificate.get("category"));
    safe.put("issueOrg", certificate.get("issueOrg"));
    safe.put("issueDate", certificate.get("issueDate"));
    safe.put("expireDate", certificate.get("expireDate"));
    safe.put("validityLabel", certificate.get("validityLabel"));
    safe.put("status", certificate.get("status"));
    safe.put("holderName", maskHolderName(certificate.get("userName")));
    return safe;
  }

  /** 姓名脱敏：保留姓氏与最后一个字，如「李明」→「李*」、「欧阳明远」→「欧**远」。 */
  private String maskHolderName(Object raw) {
    if (raw == null) {
      return null;
    }
    String name = String.valueOf(raw).trim();
    if (name.length() <= 1) {
      return name;
    }
    if (name.length() == 2) {
      return name.charAt(0) + "*";
    }
    return name.charAt(0) + "*".repeat(name.length() - 2) + name.charAt(name.length() - 1);
  }

  // ------------------------------------------------------------- 模板

  /** 证书分类统一以中文标签存储：去首尾空格，空值归为「未分类」。 */
  private String normalizeCategory(String category) {
    if (category == null || category.isBlank()) {
      return "未分类";
    }
    return category.trim();
  }

  public List<Map<String, Object>> templates() {
    return templateMapper.selectList(Wrappers.<CertificateTemplate>lambdaQuery()
            .orderByAsc(CertificateTemplate::getId)).stream()
        .map(this::toTemplateItem).toList();
  }

  @Transactional
  public Map<String, Object> createTemplate(CertificateTemplate request) {
    if (request.getTitle() == null || request.getTitle().isBlank()) {
      throw new BizException("证书名称不能为空");
    }
    request.setId(null);
    request.setCategory(normalizeCategory(request.getCategory()));
    templateMapper.insert(request);
    return toTemplateItem(request);
  }

  @Transactional
  public Map<String, Object> updateTemplate(Long id, CertificateTemplate request) {
    CertificateTemplate template = templateMapper.selectById(id);
    if (template == null) {
      throw BizException.notFound("证书模板不存在");
    }
    if (request.getTitle() != null) template.setTitle(request.getTitle());
    if (request.getLevelLabel() != null) template.setLevelLabel(request.getLevelLabel());
    if (request.getCategory() != null) {
      template.setCategory(normalizeCategory(request.getCategory()));
    }
    if (request.getIssueOrg() != null) template.setIssueOrg(request.getIssueOrg());
    if (request.getValidityMonths() != null) template.setValidityMonths(request.getValidityMonths());
    if (request.getDescription() != null) template.setDescription(request.getDescription());
    if (request.getPrivilegeText() != null) template.setPrivilegeText(request.getPrivilegeText());
    templateMapper.updateById(template);
    return toTemplateItem(template);
  }

  @Transactional
  public void removeTemplate(Long id) {
    long used = issueMapper.selectCount(Wrappers.<CertificateIssue>lambdaQuery()
        .eq(CertificateIssue::getTemplateId, id));
    if (used > 0) {
      throw new BizException("该模板已签发 " + used + " 张证书，无法删除");
    }
    templateMapper.deleteById(id);
  }

  private CertificateIssue requireIssue(Long id) {
    CertificateIssue issue = issueMapper.selectById(id);
    if (issue == null) {
      throw BizException.notFound("证书记录不存在");
    }
    return issue;
  }

  private String generateSerial(CertificateTemplate template) {
    String category = template.getCategory() == null ? "CERT"
        : template.getCategory().replaceAll("[^A-Za-z]", "").toUpperCase();
    String year = String.valueOf(LocalDate.now().getYear());
    // 8 位十六进制（约 43 亿种）：原来 4 位只有 6.5 万种，配合无限流的公开核验接口，
    // 逐个试编号就能把整库证书连同持证人姓名扒下来。
    String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    return "ZX-" + year + "-" + (category.isBlank() ? "CERT" : category) + "-" + suffix;
  }

  private String randomHash() {
    return "0x" + UUID.randomUUID().toString().replace("-", "")
        + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
  }

  private LocalDate expireDate(LocalDate issueDate, Integer months) {
    if (months == null || months <= 0) {
      return null;
    }
    return issueDate.plusMonths(months);
  }

  private LocalDate toLocalDate(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof LocalDate localDate) {
      return localDate;
    }
    if (value instanceof java.sql.Date sqlDate) {
      return sqlDate.toLocalDate();
    }
    if (value instanceof java.util.Date date) {
      return date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
    }
    String text = String.valueOf(value);
    return LocalDate.parse(text.length() >= 10 ? text.substring(0, 10) : text);
  }

  private String validityLabel(LocalDate issueDate, LocalDate expireDate) {
    if (expireDate == null) {
      return "长期有效";
    }
    if (issueDate == null) {
      return "至 " + expireDate + " 到期";
    }
    long months = ChronoUnit.MONTHS.between(issueDate, expireDate);
    if (months > 0) {
      return months + " 个月 (" + expireDate.getYear() + "年到期)";
    }
    return "至 " + expireDate + " 到期";
  }

  private String statusText(Object rawStatus) {
    Integer status = Numbers.toInteger(rawStatus);
    if (status == null) {
      return "";
    }
    return switch (status) {
      case 2 -> "已发放";
      case 3 -> "已撤销";
      default -> "待发放";
    };
  }

  private Map<String, Object> toTemplateItem(CertificateTemplate template) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", template.getId());
    item.put("title", template.getTitle());
    item.put("levelLabel", template.getLevelLabel());
    item.put("category", template.getCategory());
    item.put("issueOrg", template.getIssueOrg());
    item.put("validityMonths", template.getValidityMonths());
    item.put("description", template.getDescription());
    item.put("privilegeText", template.getPrivilegeText());
    return item;
  }

  public record IssueSaveRequest(Long templateId, Long userId, String serialNumber,
      LocalDate issueDate, LocalDate expireDate, String validityLabel,
      Integer status, String blockchainHash) {
  }
}
