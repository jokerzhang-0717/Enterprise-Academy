package com.joker.emp.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joker.emp.common.BizException;
import com.joker.emp.common.PageResult;
import com.joker.emp.entity.Course;
import com.joker.emp.entity.CourseEvaluation;
import com.joker.emp.mapper.CourseEvaluationMapper;
import com.joker.emp.mapper.CourseMapper;
import com.joker.emp.security.AuthContext;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 培训评价：学员提交对课程内容与培训效果的评价，管理端统一管理与统计分析。
 *
 * <p>一人一课一条记录：再次提交视为修改，避免同一学员反复刷分。
 */
@Service
public class CourseEvaluationService {

  private static final int CONTENT_MIN = 2;
  private static final int CONTENT_MAX = 500;
  private static final int LIST_LIMIT = 50;
  private static final int TOP_LIMIT = 5;

  private final CourseEvaluationMapper evaluationMapper;
  private final CourseMapper courseMapper;
  private final OperationLogService logService;

  public CourseEvaluationService(CourseEvaluationMapper evaluationMapper, CourseMapper courseMapper,
      OperationLogService logService) {
    this.evaluationMapper = evaluationMapper;
    this.courseMapper = courseMapper;
    this.logService = logService;
  }

  /** 学员端：课程平均分、评价条数、最近评价，以及「我的评价」回填。 */
  public Map<String, Object> courseSummary(Long courseId) {
    Course course = requireCourse(courseId);
    Map<String, Object> stats = evaluationMapper.selectCourseSummary(courseId);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("courseId", courseId);
    result.put("courseTitle", course.getTitle());
    result.put("evaluationCount", toInt(stats == null ? null : stats.get("evaluationCount")));
    result.put("averageRating", toDouble(stats == null ? null : stats.get("averageRating")));
    result.put("canEvaluate", Integer.valueOf(2).equals(course.getStatus()));

    CourseEvaluation mine = findMine(courseId, AuthContext.userId());
    result.put("myRating", mine == null ? null : mine.getRating());
    result.put("myContent", mine == null ? null : mine.getContent());
    result.put("mySuggestion", mine == null ? null : mine.getSuggestion());
    result.put("myUpdatedAt", mine == null ? null : mine.getUpdatedAt());

    List<Map<String, Object>> list = evaluationMapper.selectCourseEvaluations(courseId, LIST_LIMIT);
    for (Map<String, Object> row : list) {
      row.put("userName", maskName(row.get("userName")));
    }
    result.put("list", list);
    return result;
  }

  /** 学员提交/修改评价，返回最新的课程评价汇总。 */
  @Transactional
  public Map<String, Object> save(Long courseId, Integer rating, String content, String suggestion) {
    Course course = requireCourse(courseId);
    if (!Integer.valueOf(2).equals(course.getStatus())) {
      throw new BizException("课程尚未上架，暂不能评价");
    }
    if (rating == null || rating < 1 || rating > 5) {
      throw new BizException("请先选择 1-5 星评分");
    }
    String text = content == null ? "" : content.trim();
    if (text.length() < CONTENT_MIN) {
      throw new BizException("评价内容至少写 2 个字");
    }
    if (text.length() > CONTENT_MAX) {
      throw new BizException("评价内容最多 500 个字");
    }
    String advice = suggestion == null ? null : suggestion.trim();
    if (advice != null && advice.isEmpty()) {
      advice = null;
    }
    if (advice != null && advice.length() > CONTENT_MAX) {
      throw new BizException("改进建议最多 500 个字");
    }

    Long userId = AuthContext.userId();
    CourseEvaluation exist = findMine(courseId, userId);
    boolean created = exist == null;
    CourseEvaluation row = created ? new CourseEvaluation() : exist;
    row.setCourseId(courseId);
    row.setUserId(userId);
    row.setRating(rating);
    row.setContent(text);
    row.setSuggestion(advice);
    if (created) {
      evaluationMapper.insert(row);
    } else {
      evaluationMapper.updateById(row);
    }
    logService.record("course", (created ? "评价课程 " : "修改课程评价 ") + course.getTitle(),
        "course_evaluation", row.getId());
    return courseSummary(courseId);
  }

  public PageResult<Map<String, Object>> page(long page, long size, String keyword, Long courseId,
      Integer rating) {
    IPage<Map<String, Object>> result = evaluationMapper.selectAdminPage(new Page<>(page, size),
        keyword, courseId, rating);
    return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(),
        result.getRecords());
  }

  /** 管理端：总量指标 + 评分分布（补齐 5→1 全部档位）+ 高分课程榜。 */
  public Map<String, Object> overview() {
    Map<String, Object> stats = evaluationMapper.selectOverview();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("totalCount", toInt(stats == null ? null : stats.get("totalCount")));
    result.put("averageRating", toDouble(stats == null ? null : stats.get("averageRating")));
    result.put("ratedCourses", toInt(stats == null ? null : stats.get("ratedCourses")));
    result.put("ratedUsers", toInt(stats == null ? null : stats.get("ratedUsers")));

    Map<Integer, Integer> counts = new LinkedHashMap<>();
    for (int star = 5; star >= 1; star -= 1) {
      counts.put(star, 0);
    }
    for (Map<String, Object> row : evaluationMapper.selectRatingDistribution()) {
      counts.put(toInt(row.get("rating")), toInt(row.get("count")));
    }
    int total = Integer.parseInt(String.valueOf(result.get("totalCount")));
    List<Map<String, Object>> distribution = new ArrayList<>();
    counts.forEach((star, count) -> {
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("rating", star);
      item.put("count", count);
      item.put("percent", total == 0 ? 0 : Math.round(count * 1000.0 / total) / 10.0);
      distribution.add(item);
    });
    result.put("distribution", distribution);
    result.put("topCourses", evaluationMapper.selectTopCourses(TOP_LIMIT));
    return result;
  }

  @Transactional
  public void remove(Long id) {
    CourseEvaluation row = evaluationMapper.selectById(id);
    if (row == null) {
      throw new BizException("评价记录不存在或已删除");
    }
    evaluationMapper.deleteById(id);
    logService.record("course", "删除课程评价 #" + id, "course_evaluation", id);
  }

  /** 学员删除自己发布的评价。 */
  @Transactional
  public void deleteMine(Long courseId) {
    CourseEvaluation mine = findMine(courseId, AuthContext.userId());
    if (mine == null) {
      throw new BizException("你还没有评价过这门课");
    }
    evaluationMapper.deleteById(mine.getId());
    logService.record("course", "撤回课程评价 #" + mine.getId(), "course_evaluation", mine.getId());
  }

  private CourseEvaluation findMine(Long courseId, Long userId) {
    return evaluationMapper.selectOne(Wrappers.<CourseEvaluation>lambdaQuery()
        .eq(CourseEvaluation::getCourseId, courseId)
        .eq(CourseEvaluation::getUserId, userId)
        .last("LIMIT 1"));
  }

  private Course requireCourse(Long courseId) {
    Course course = courseId == null ? null : courseMapper.selectById(courseId);
    if (course == null) {
      throw new BizException("课程不存在或已删除");
    }
    return course;
  }

  /** 评价列表只露姓：张*，避免学员端互相看到完整姓名。 */
  private String maskName(Object name) {
    String text = name == null ? "" : String.valueOf(name).trim();
    if (text.isEmpty()) {
      return "匿名学员";
    }
    return text.charAt(0) + "**";
  }

  private int toInt(Object value) {
    if (value == null) {
      return 0;
    }
    return Integer.parseInt(String.valueOf(value).split("\\.")[0]);
  }

  private Double toDouble(Object value) {
    if (value == null) {
      return null;
    }
    return Double.valueOf(String.valueOf(value));
  }
}