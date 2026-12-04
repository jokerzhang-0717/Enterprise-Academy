package com.joker.emp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.joker.emp.entity.AnnouncementRead;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AnnouncementReadMapper extends BaseMapper<AnnouncementRead> {

  /** 一次写入多条已读记录，避免“全部已读”逐条插入；SQL 见 resources/mapper/AnnouncementReadMapper.xml。 */
  int insertBatch(@Param("items") List<AnnouncementRead> items);

  /**
   * 单条已读回执的幂等写入（INSERT ... ON DUPLICATE KEY UPDATE），
   * 并发打开同一条公告时不会撞 uk_announcement_read 抛约束异常。
   */
  int insertIgnore(@Param("announcementId") Long announcementId,
      @Param("userId") Long userId,
      @Param("readAt") LocalDateTime readAt);
}
