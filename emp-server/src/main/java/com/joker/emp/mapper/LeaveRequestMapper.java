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

  /**
   * MySQL 命名锁（GET_LOCK），用来串行化"取号 + 插入"。
   * 返回 1 = 拿到锁，0 = 等待超时，null = 出错。锁随连接释放，这里显式解锁。
   */
  @Select("SELECT GET_LOCK(#{name}, 3)")
  Integer acquireNamedLock(@Param("name") String name);

  @Select("SELECT RELEASE_LOCK(#{name})")
  Integer releaseNamedLock(@Param("name") String name);

  /**
   * 取号专用的加锁读：当前事务的普通 SELECT 走 REPEATABLE READ 快照，
   * 看不到"刚提交/正在提交"的上一条记录，会反复算出同一个号；
   * 加锁读读的是最新已提交版本，并且会等前一条插入提交完成，正好补上命名锁的边界。
   */
  String selectLatestFlowNoForUpdate(@Param("date") String date);
}