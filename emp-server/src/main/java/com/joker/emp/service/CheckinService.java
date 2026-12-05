package com.joker.emp.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joker.emp.common.BizException;
import com.joker.emp.common.Numbers;
import com.joker.emp.common.PageResult;
import com.joker.emp.entity.CheckinRecord;
import com.joker.emp.entity.SysUser;
import com.joker.emp.mapper.CheckinRecordMapper;
import com.joker.emp.mapper.SysUserMapper;
import com.joker.emp.security.AuthContext;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckinService {

  private final CheckinRecordMapper checkinMapper;
  private final SysUserMapper userMapper;
  private final OperationLogService logService;

  public CheckinService(CheckinRecordMapper checkinMapper, SysUserMapper userMapper,
      OperationLogService logService) {
    this.checkinMapper = checkinMapper;
    this.userMapper = userMapper;
    this.logService = logService;
  }

  public PageResult<Map<String, Object>> page(long page, long size, LocalDate date,
      Integer status, String keyword) {
    IPage<Map<String, Object>> result = checkinMapper.selectAdminPage(new Page<>(page, size),
        date, status, keyword);
    for (Map<String, Object> row : result.getRecords()) {
      row.put("statusLabel", statusText(row.get("status")));
    }
    return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(),
        result.getRecords());
  }

  /** 区间导出：按日期范围一次性取回签到明细，供管理端「导出本月」使用。 */
  public List<Map<String, Object>> range(LocalDate from, LocalDate to, Integer status,
      String keyword) {
    List<Map<String, Object>> rows = checkinMapper.selectAdminRange(from, to, status, keyword);
    for (Map<String, Object> row : rows) {
      row.put("statusLabel", statusText(row.get("status")));
    }
    return rows;
  }

  public List<Map<String, Object>> myList(LocalDate from, LocalDate to) {
    List<Map<String, Object>> rows = checkinMapper.selectMyList(AuthContext.userId(), from, to);
    for (Map<String, Object> row : rows) {
      row.put("statusLabel", statusText(row.get("status")));
    }
    return rows;
  }

  public Map<String, Object> today() {
    LocalDate today = LocalDate.now();
    CheckinRecord record = checkinMapper.selectOne(Wrappers.<CheckinRecord>lambdaQuery()
        .eq(CheckinRecord::getUserId, AuthContext.userId())
        .eq(CheckinRecord::getCheckinDate, today)
        .last("LIMIT 1"));
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("date", today);
    result.put("checkedIn", record != null && record.getCheckInTime() != null);
    result.put("checkedOut", record != null && record.getCheckOutTime() != null);
    if (record != null) {
      result.put("record", toItem(record));
    }
    return result;
  }

  @Transactional
  public Map<String, Object> checkIn() {
    Long userId = AuthContext.userId();
    LocalDate today = LocalDate.now();
    CheckinRecord exists = checkinMapper.selectOne(Wrappers.<CheckinRecord>lambdaQuery()
        .eq(CheckinRecord::getUserId, userId)
        .eq(CheckinRecord::getCheckinDate, today)
        .last("LIMIT 1"));
    if (exists != null && exists.getCheckInTime() != null) {
      throw new BizException("今天已经签到过了");
    }
    LocalTime now = LocalTime.now().truncatedTo(ChronoUnit.SECONDS);
    if (exists == null) {
      exists = new CheckinRecord();
      exists.setUserId(userId);
      exists.setCheckinDate(today);
      exists.setCheckInTime(now);
      exists.setStatus(now.isAfter(LocalTime.of(9, 0)) ? 2 : 1);
      checkinMapper.insert(exists);
    } else {
      // 管理员已经给出结论的记录（迟到/缺勤/早退）不能被学员自己"补签到"覆盖掉，
      // 否则考勤统计会被人随手改掉；要改只能由管理员在处理补录里改。
      Integer existingStatus = exists.getStatus();
      if (existingStatus != null && existingStatus != 1) {
        throw new BizException("今日考勤已被标记为" + statusText(existingStatus)
            + "，请联系管理员处理后再签到");
      }
      exists.setCheckInTime(now);
      exists.setStatus(now.isAfter(LocalTime.of(9, 0)) ? 2 : 1);
      checkinMapper.updateById(exists);
    }
    logService.record("user", "完成签到", "checkin", exists.getId());
    return toItem(exists);
  }

  @Transactional
  public Map<String, Object> checkOut() {
    LocalDate today = LocalDate.now();
    CheckinRecord record = checkinMapper.selectOne(Wrappers.<CheckinRecord>lambdaQuery()
        .eq(CheckinRecord::getUserId, AuthContext.userId())
        .eq(CheckinRecord::getCheckinDate, today)
        .last("LIMIT 1"));
    if (record == null || record.getCheckInTime() == null) {
      throw new BizException("请先签到");
    }
    if (record.getCheckOutTime() != null) {
      throw new BizException("今天已经签退过了");
    }
    LocalTime now = LocalTime.now().truncatedTo(ChronoUnit.SECONDS);
    record.setCheckOutTime(now);
    // 只把"正常签到"降级为早退；迟到(2)、缺勤(3) 是更严重的既有判定，不能被覆盖掉。
    Integer currentStatus = record.getStatus();
    if (now.isBefore(LocalTime.of(18, 0)) && (currentStatus == null || currentStatus == 1)) {
      record.setStatus(4);
    }
    checkinMapper.updateById(record);
    logService.record("user", "完成签退", "checkin", record.getId());
    return toItem(record);
  }

  @Transactional
  public Map<String, Object> create(CheckinSaveRequest request) {
    if (request.userId() == null || request.checkinDate() == null) {
      throw new BizException("请选择学员与签到日期");
    }
    if (userMapper.selectById(request.userId()) == null) {
      throw BizException.notFound("学员不存在");
    }
    CheckinRecord exists = checkinMapper.selectOne(Wrappers.<CheckinRecord>lambdaQuery()
        .eq(CheckinRecord::getUserId, request.userId())
        .eq(CheckinRecord::getCheckinDate, request.checkinDate())
        .last("LIMIT 1"));
    if (exists != null) {
      throw new BizException(409, "该学员当天已有签到记录");
    }
    CheckinRecord record = new CheckinRecord();
    record.setUserId(request.userId());
    record.setCheckinDate(request.checkinDate());
    record.setCheckInTime(request.checkInTime());
    record.setCheckOutTime(request.checkOutTime());
    record.setStatus(request.status() == null
        ? (request.checkInTime() == null ? 3 : 1) : request.status());
    validateRecord(record);
    checkinMapper.insert(record);
    logService.record("user", "补录签到记录", "checkin", record.getId());
    return toItem(record);
  }

  @Transactional
  public Map<String, Object> update(Long id, CheckinUpdateRequest request) {
    CheckinRecord record = requireRecord(id);
    if (request.checkinDate() != null && !request.checkinDate().equals(record.getCheckinDate())) {
      CheckinRecord duplicate = checkinMapper.selectOne(Wrappers.<CheckinRecord>lambdaQuery()
          .eq(CheckinRecord::getUserId, record.getUserId())
          .eq(CheckinRecord::getCheckinDate, request.checkinDate())
          .ne(CheckinRecord::getId, id)
          .last("LIMIT 1"));
      if (duplicate != null) {
        throw new BizException(409, "该学员当天已有签到记录");
      }
    }
    if (request.checkinDate() != null) record.setCheckinDate(request.checkinDate());
    if (request.checkInTime() != null) record.setCheckInTime(parseTime(request.checkInTime()));
    if (request.checkOutTime() != null) record.setCheckOutTime(parseTime(request.checkOutTime()));
    if (request.status() != null) record.setStatus(request.status());
    validateRecord(record);
    checkinMapper.updateById(record);
    logService.record("user", "更新签到记录", "checkin", id);
    return toItem(record);
  }

  private void validateRecord(CheckinRecord record) {
    Integer status = record.getStatus();
    if (status == null || status < 1 || status > 4) {
      throw new BizException("考勤状态只能是 1 正常 / 2 迟到 / 3 缺勤 / 4 早退");
    }
    if (record.getCheckinDate() != null && record.getCheckinDate().isAfter(LocalDate.now())) {
      throw new BizException("签到日期不能晚于今天");
    }
    LocalTime in = record.getCheckInTime();
    LocalTime out = record.getCheckOutTime();
    if (in != null && out != null && out.isBefore(in)) {
      throw new BizException("签退时间不能早于签到时间");
    }
  }

  private LocalTime parseTime(String value) {
    if (value.isBlank()) {
      return null;
    }
    try {
      return LocalTime.parse(value);
    } catch (DateTimeParseException exception) {
      throw new BizException("签到时间格式不正确");
    }
  }

  @Transactional
  public void remove(Long id) {
    requireRecord(id);
    checkinMapper.deleteById(id);
    logService.record("user", "删除签到记录", "checkin", id);
  }

  private CheckinRecord requireRecord(Long id) {
    CheckinRecord record = checkinMapper.selectById(id);
    if (record == null) {
      throw BizException.notFound("签到记录不存在");
    }
    return record;
  }

  private Map<String, Object> toItem(CheckinRecord record) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", record.getId());
    item.put("userId", record.getUserId());
    item.put("checkinDate", record.getCheckinDate());
    item.put("checkInTime", record.getCheckInTime());
    item.put("checkOutTime", record.getCheckOutTime());
    item.put("status", record.getStatus());
    item.put("statusLabel", statusText(record.getStatus()));
    if (record.getUserId() != null) {
      SysUser user = userMapper.selectById(record.getUserId());
      item.put("userName", user == null ? null : user.getName());
      item.put("employeeNo", user == null ? null : user.getEmployeeNo());
    }
    return item;
  }

  private String statusText(Object rawStatus) {
    Integer status = Numbers.toInteger(rawStatus);
    if (status == null) {
      return "";
    }
    return switch (status) {
      case 2 -> "迟到";
      case 3 -> "缺勤";
      case 4 -> "早退";
      default -> "正常";
    };
  }

  public record CheckinSaveRequest(@NotNull(message = "请选择学员") Long userId,
                                   @NotNull(message = "请选择签到日期") LocalDate checkinDate,
                                   LocalTime checkInTime, LocalTime checkOutTime,
                                   Integer status) {
  }

  public record CheckinUpdateRequest(LocalDate checkinDate,
      String checkInTime, String checkOutTime, Integer status) {
  }
}
