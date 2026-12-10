package com.joker.emp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.joker.emp.entity.LeaveRequest;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface LeaveRequestMapper extends BaseMapper<LeaveRequest> {

  IPage<Map<String, Object>> selectAdminPage(IPage<?> page,
      @Param("status") Integer status, @Param("keyword") String keyword);

  List<Map<String, Object>> selectMyList(@Param("userId") Long userId,
      @Param("status") Integer status);

  /** 当天最新的请假流水号，包含已逻辑删除的记录；flow_no 有唯一约束。 */
  String selectLatestFlowNo(@Param("date") String date);

/** MySQL 命名锁串行化取号+插入，1=拿到 0=超时 null=出错 */
  @Select("SELECT GET_LOCK(#{name}, 3)")
  Integer acquireNamedLock(@Param("name") String name);

  @Select("SELECT RELEASE_LOCK(#{name})")
  Integer releaseNamedLock(@Param("name") String name);

/** 取号专用加锁读，普通 SELECT 走快照看不到未提交的号 */
  String selectLatestFlowNoForUpdate(@Param("date") String date);
}