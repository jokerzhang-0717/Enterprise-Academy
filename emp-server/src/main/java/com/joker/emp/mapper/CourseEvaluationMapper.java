package com.joker.emp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.joker.emp.entity.CourseEvaluation;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CourseEvaluationMapper extends BaseMapper<CourseEvaluation> {

  Map<String, Object> selectCourseSummary(@Param("courseId") Long courseId);

  List<Map<String, Object>> selectCourseEvaluations(@Param("courseId") Long courseId,
      @Param("limit") int limit);

  Map<String, Object> selectOverview();

  List<Map<String, Object>> selectRatingDistribution();

  List<Map<String, Object>> selectTopCourses(@Param("limit") int limit);

  IPage<Map<String, Object>> selectAdminPage(IPage<?> page,
      @Param("keyword") String keyword,
      @Param("courseId") Long courseId,
      @Param("rating") Integer rating);
}