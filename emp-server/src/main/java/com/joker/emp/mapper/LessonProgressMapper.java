package com.joker.emp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.joker.emp.entity.LessonProgress;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface LessonProgressMapper extends BaseMapper<LessonProgress> {

  /** 幂等创建进度行，并发首写不会撞 uk_lesson_progress。 */
  int insertOrIgnore(@Param("userId") Long userId, @Param("lessonId") Long lessonId);

  /** 同一课程里除当前课时外，已经累计的观看秒数（用于课程级防刷预算）。 */
  int sumWatchedSecondsInCourseExcluding(@Param("userId") Long userId,
      @Param("courseId") Long courseId, @Param("lessonId") Long lessonId);
}