package com.joker.emp.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joker.emp.common.BizException;
import com.joker.emp.common.PageResult;
import com.joker.emp.entity.Course;
import com.joker.emp.entity.CourseCategory;
import com.joker.emp.entity.CourseLesson;
import com.joker.emp.entity.Enrollment;
import com.joker.emp.entity.Instructor;
import com.joker.emp.entity.LessonProgress;
import com.joker.emp.mapper.CourseCategoryMapper;
import com.joker.emp.mapper.CourseLessonMapper;
import com.joker.emp.mapper.CourseMapper;
import com.joker.emp.mapper.EnrollmentMapper;
import com.joker.emp.mapper.InstructorMapper;
import com.joker.emp.mapper.LessonProgressMapper;
import com.joker.emp.security.AuthContext;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import net.sourceforge.pinyin4j.PinyinHelper;
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType;
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat;
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType;
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType;
import net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseService {

/** 拼音输出格式，不带声调 */
  private static final HanyuPinyinOutputFormat PINYIN_FORMAT = buildPinyinFormat();

  private static HanyuPinyinOutputFormat buildPinyinFormat() {
    HanyuPinyinOutputFormat f = new HanyuPinyinOutputFormat();
    f.setCaseType(HanyuPinyinCaseType.LOWERCASE);
    f.setToneType(HanyuPinyinToneType.WITHOUT_TONE);
    f.setVCharType(HanyuPinyinVCharType.WITH_V);
    return f;
  }

  private final CourseMapper courseMapper;
  private final CourseCategoryMapper categoryMapper;
  private final CourseLessonMapper lessonMapper;
  private final InstructorMapper instructorMapper;
  private final EnrollmentMapper enrollmentMapper;
  private final LessonProgressMapper lessonProgressMapper;
  private final OperationLogService logService;

  public CourseService(CourseMapper courseMapper, CourseCategoryMapper categoryMapper,
      CourseLessonMapper lessonMapper,
      InstructorMapper instructorMapper, EnrollmentMapper enrollmentMapper,
      LessonProgressMapper lessonProgressMapper, OperationLogService logService) {
    this.courseMapper = courseMapper;
    this.categoryMapper = categoryMapper;
    this.lessonMapper = lessonMapper;
    this.instructorMapper = instructorMapper;
    this.enrollmentMapper = enrollmentMapper;
    this.lessonProgressMapper = lessonProgressMapper;
    this.logService = logService;
  }


  public PageResult<Map<String, Object>> page(long page, long size, String keyword,
      Long categoryId, Integer status) {
    IPage<Course> result = courseMapper.selectPage(new Page<>(page, size),
        Wrappers.<Course>lambdaQuery()
            .eq(categoryId != null, Course::getCategoryId, categoryId)
            .eq(status != null, Course::getStatus, status)
            .and(keyword != null && !keyword.isBlank(), w -> w
                .like(Course::getTitle, keyword)
                .or().like(Course::getSummary, keyword))
            .orderByDesc(Course::getUpdatedAt)
            .orderByDesc(Course::getId));

    Map<Long, CourseCategory> categories = categoryMapper.selectList(null).stream()
        .collect(Collectors.toMap(CourseCategory::getId, Function.identity()));
    Map<Long, Instructor> instructors = instructorMapper.selectList(null).stream()
        .collect(Collectors.toMap(Instructor::getId, Function.identity()));

    List<Map<String, Object>> records = new ArrayList<>();
    for (Course course : result.getRecords()) {
      records.add(toAdminItem(course, categories.get(course.getCategoryId()),
          course.getInstructorId() == null ? null : instructors.get(course.getInstructorId())));
    }
    return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(), records);
  }

  public Map<String, Object> detail(Long id, Long userId) {
    Course course = requireCourse(id);
    Map<String, Object> item = toAdminItem(course,
        course.getCategoryId() == null ? null : categoryMapper.selectById(course.getCategoryId()),
        course.getInstructorId() == null ? null : instructorMapper.selectById(course.getInstructorId()));

    List<CourseLesson> lessons = lessonMapper.selectList(Wrappers.<CourseLesson>lambdaQuery()
        .eq(CourseLesson::getCourseId, id)
        .orderByAsc(CourseLesson::getSortNo)
        .orderByAsc(CourseLesson::getId));
    Map<Long, LessonProgress> progress = new LinkedHashMap<>();
    Enrollment enrollment = null;
    if (userId != null) {
      enrollment = enrollmentMapper.selectOne(Wrappers.<Enrollment>lambdaQuery()
          .eq(Enrollment::getUserId, userId)
          .eq(Enrollment::getCourseId, id)
          .last("LIMIT 1"));
      if (!lessons.isEmpty()) {
        Map<Long, LessonProgress> map = lessonProgressMapper.selectList(
                Wrappers.<LessonProgress>lambdaQuery()
                    .eq(LessonProgress::getUserId, userId)
                    .in(LessonProgress::getLessonId,
                        lessons.stream().map(CourseLesson::getId).toList()))
            .stream().collect(Collectors.toMap(LessonProgress::getLessonId, Function.identity()));
        progress.putAll(map);
      }
    }

    List<Map<String, Object>> lessonItems = new ArrayList<>();
    for (CourseLesson lesson : lessons) {
      LessonProgress lp = progress.get(lesson.getId());
      Map<String, Object> li = new LinkedHashMap<>();
      li.put("id", lesson.getId());
      li.put("courseId", lesson.getCourseId());
      li.put("title", lesson.getTitle());
      li.put("durationSeconds", lesson.getDurationSeconds());
      li.put("videoUrl", lesson.getVideoUrl());
      li.put("sortNo", lesson.getSortNo());
      li.put("completed", lp != null && Boolean.TRUE.equals(lp.getIsCompleted()));
      li.put("watchedSeconds", lp == null ? 0 : lp.getWatchedSeconds());
      li.put("lastStudiedAt", lp == null ? null : lp.getUpdatedAt());
      lessonItems.add(li);
    }
    item.put("lessons", lessonItems);
    item.put("progressPercent", enrollment == null ? 0 : enrollment.getProgressPercent());
    item.put("enrollmentStatus", enrollment == null ? null : enrollment.getStatus());
    item.put("lastStudiedAt", enrollment == null ? null : enrollment.getLastStudiedAt());
    return item;
  }

  @Transactional
  public Map<String, Object> create(CourseSaveRequest request) {
    validateCourse(request);
    validateCourseStatus(request.status());
    Course course = new Course();
    apply(course, request);
    course.setStatus(request.status() == null ? 1 : request.status());
    courseMapper.insert(course);
    logService.record("course", "新增课程 " + course.getTitle(), "course", course.getId());
    return detail(course.getId(), null);
  }

  @Transactional
  public Map<String, Object> update(Long id, CourseSaveRequest request) {
    Course course = requireCourse(id);
    if (request.title() != null && request.title().isBlank()) {
      throw new BizException("课程标题不能为空");
    }
    validateCourseStatus(request.status());
    apply(course, request);
    if (request.status() != null) {
      course.setStatus(request.status());
    }
    courseMapper.updateById(course);
    logService.record("course", "更新课程 " + course.getTitle(), "course", id);
    return detail(id, null);
  }

/** 状态只能是 1 草稿 2 上架 3 下架 */
  private void validateCourseStatus(Integer status) {
    if (status != null && (status < 1 || status > 3)) {
      throw new BizException("课程状态只能是 1 草稿 / 2 上架 / 3 下架");
    }
  }

  @Transactional
  public void remove(Long id) {
    Course course = requireCourse(id);
    courseMapper.deleteById(id);
    logService.record("course", "删除课程 " + course.getTitle(), "course", id);
  }

  @Transactional
  public void updateStatus(Long id, Integer status) {
    if (status == null || status < 1 || status > 3) {
      throw new BizException("课程状态只能是 1 草稿 / 2 已上架 / 3 已下架");
    }
    Course course = requireCourse(id);
    Course update = new Course();
    update.setId(id);
    update.setStatus(status);
    courseMapper.updateById(update);
    String label = status == 1 ? "草稿" : status == 2 ? "上架" : "下架";
    logService.record("course", label + "课程 " + course.getTitle(), "course", id);
  }


  @Transactional
  public Map<String, Object> saveLesson(Long courseId, Long lessonId,
      LessonSaveRequest request) {
    requireCourse(courseId);
    CourseLesson lesson;
    if (lessonId == null) {
      lesson = new CourseLesson();
      lesson.setCourseId(courseId);
    } else {
      lesson = lessonMapper.selectById(lessonId);
      if (lesson == null || !courseId.equals(lesson.getCourseId())) {
        throw BizException.notFound("课时不存在");
      }
    }
    if (request.title() == null || request.title().isBlank()) {
      throw new BizException("课时标题不能为空");
    }
    lesson.setTitle(request.title());
    lesson.setDurationSeconds(request.durationSeconds() == null ? 0 : request.durationSeconds());
    lesson.setVideoUrl(request.videoUrl());
    lesson.setSortNo(request.sortNo() == null ? nextLessonSort(courseId) : request.sortNo());
    if (lessonId == null) {
      lessonMapper.insert(lesson);
// 课时多了，报名学员的完成度要重算
      recomputeEnrollmentOfCourse(courseId);
    } else {
      lessonMapper.updateById(lesson);
    }
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", lesson.getId());
    item.put("courseId", courseId);
    item.put("title", lesson.getTitle());
    item.put("durationSeconds", lesson.getDurationSeconds());
    item.put("videoUrl", lesson.getVideoUrl());
    item.put("sortNo", lesson.getSortNo());
    return item;
  }

  @Transactional
  public void removeLesson(Long courseId, Long lessonId) {
    CourseLesson lesson = lessonMapper.selectById(lessonId);
    if (lesson == null || !courseId.equals(lesson.getCourseId())) {
      throw BizException.notFound("课时不存在");
    }
// 删课时会带走对应的进度记录，得把完成度补回来
    List<Long> affectedUsers = lessonProgressMapper.selectList(
            Wrappers.<LessonProgress>lambdaQuery().eq(LessonProgress::getLessonId, lessonId))
        .stream().map(LessonProgress::getUserId).distinct().toList();
    lessonProgressMapper.delete(Wrappers.<LessonProgress>lambdaQuery()
        .eq(LessonProgress::getLessonId, lessonId));
    lessonMapper.deleteById(lessonId);
    for (Long affectedUser : affectedUsers) {
      recomputeEnrollment(affectedUser, courseId);
    }
  }

/** 按已完成课时重算某人的学习进度 */
  private void recomputeEnrollment(Long userId, Long courseId) {
    Enrollment enrollment = enrollmentMapper.selectOne(Wrappers.<Enrollment>lambdaQuery()
        .eq(Enrollment::getUserId, userId)
        .eq(Enrollment::getCourseId, courseId)
        .last("LIMIT 1"));
    if (enrollment == null) {
      return;
    }
    long total = lessonMapper.countByCourse(courseId);
    long done = lessonProgressMapper.selectCount(Wrappers.<LessonProgress>lambdaQuery()
        .eq(LessonProgress::getUserId, userId)
        .eq(LessonProgress::getIsCompleted, true)
        .inSql(LessonProgress::getLessonId,
            "SELECT l.id FROM course_lesson l WHERE l.course_id = " + courseId));
    enrollment.setCompletedLessonCount((int) done);
    int percent = total == 0 ? 0 : (int) Math.floor(done * 100.0 / total);
    enrollment.setProgressPercent(Math.min(100, percent));
    boolean studied = enrollment.getStudyHours() != null && enrollment.getStudyHours().signum() > 0;
    if (total > 0 && done >= total) {
      enrollment.setStatus(3);
      enrollment.setProgressPercent(100);
    } else if (done > 0 || studied) {
      enrollment.setStatus(2);
    } else {
      enrollment.setStatus(1);
    }
    enrollmentMapper.updateById(enrollment);
  }

/** 课时数量变了以后，重算这门课所有报名学员的完成度 */
  private void recomputeEnrollmentOfCourse(Long courseId) {
    List<Long> userIds = enrollmentMapper.selectList(Wrappers.<Enrollment>lambdaQuery()
            .eq(Enrollment::getCourseId, courseId))
        .stream().map(Enrollment::getUserId).distinct().toList();
    for (Long userId : userIds) {
      recomputeEnrollment(userId, courseId);
    }
  }


  public PageResult<Map<String, Object>> catalog(long page, long size, String keyword,
      String categoryCode, String status) {
    Long userId = AuthContext.userId();
    Long categoryId = null;
    if (categoryCode != null && !categoryCode.isBlank()) {
      CourseCategory category = categoryMapper.selectOne(Wrappers.<CourseCategory>lambdaQuery()
          .eq(CourseCategory::getCode, categoryCode)
          .last("LIMIT 1"));
      if (category == null) {
        return PageResult.of(0, page, size, List.of());
      }
      categoryId = category.getId();
    }

    LambdaQueryWrapper<Course> wrapper = Wrappers.<Course>lambdaQuery()
        .eq(Course::getStatus, 2)
        .eq(categoryId != null, Course::getCategoryId, categoryId)
        .and(keyword != null && !keyword.isBlank(), w -> w
            .like(Course::getTitle, keyword)
            .or().like(Course::getSummary, keyword))
        .orderByDesc(Course::getUpdatedAt)
        .orderByDesc(Course::getId);
    applyStatusFilter(wrapper, userId, status);
// size<=0 时列表空但 total 正常，分页会整页空白
    long pageNo = page < 1 ? 1 : page;
    long pageSize = size < 1 ? 12 : Math.min(size, MAX_PAGE_SIZE);
    IPage<Course> result = courseMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);

    Map<Long, Enrollment> enrollments = enrollmentsOf(userId,
        result.getRecords().stream().map(Course::getId).toList());
    Map<Long, CourseCategory> categories = categoryMapper.selectList(null).stream()
        .collect(Collectors.toMap(CourseCategory::getId, Function.identity()));
    Map<Long, Instructor> instructors = instructorMapper.selectList(null).stream()
        .collect(Collectors.toMap(Instructor::getId, Function.identity()));

    List<Map<String, Object>> records = new ArrayList<>();
    for (Course course : result.getRecords()) {
      Map<String, Object> item = toLearnerItem(course, categories.get(course.getCategoryId()),
          course.getInstructorId() == null ? null : instructors.get(course.getInstructorId()));
      applyEnrollment(item, enrollments.get(course.getId()));
      records.add(item);
    }
    return PageResult.of(result.getTotal(), pageNo, pageSize, records);
  }

  private void applyStatusFilter(LambdaQueryWrapper<Course> wrapper, Long userId, String status) {
    if (status == null || status.isBlank()) {
      return;
    }
    switch (status) {
      case "studying" -> wrapper.exists(
          "SELECT 1 FROM enrollment e WHERE e.course_id = course.id AND e.user_id = {0} AND e.status = 2",
          userId);
      case "completed" -> wrapper.exists(
          "SELECT 1 FROM enrollment e WHERE e.course_id = course.id AND e.user_id = {0} AND e.status = 3",
          userId);
      case "not_started" -> wrapper.notExists(
          "SELECT 1 FROM enrollment e WHERE e.course_id = course.id AND e.user_id = {0} AND e.status IN (2, 3)",
          userId);
      default -> {
// 未知状态值不过滤，返回全部在架课程
      }
    }
  }

  public Map<String, Object> catalogDetail(Long id) {
    Course course = requireCourse(id);
    if (!Integer.valueOf(2).equals(course.getStatus())) {
      throw BizException.notFound("课程不存在或未上架");
    }
    Map<String, Object> item = detail(id, AuthContext.userId());
    Enrollment enrollment = enrollmentMapper.selectOne(Wrappers.<Enrollment>lambdaQuery()
        .eq(Enrollment::getUserId, AuthContext.userId())
        .eq(Enrollment::getCourseId, id)
        .last("LIMIT 1"));
    applyEnrollment(item, enrollment);
    return item;
  }

  @Transactional
// 并发首次进入可能都查不到选课记录，靠幂等 INSERT 兜住
  protected Enrollment ensureEnrollment(Long userId, Long courseId) {
    enrollmentMapper.insertOrIgnore(userId, courseId);
    return enrollmentMapper.selectOne(Wrappers.<Enrollment>lambdaQuery()
        .eq(Enrollment::getUserId, userId)
        .eq(Enrollment::getCourseId, courseId)
        .last("LIMIT 1"));
  }

  public Map<String, Object> enroll(Long courseId) {
    Long userId = AuthContext.userId();
    Course course = requireCourse(courseId);
    if (!Integer.valueOf(2).equals(course.getStatus())) {
      throw new BizException("该课程尚未上架");
    }
    Enrollment enrollment = ensureEnrollment(userId, courseId);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("enrollmentId", enrollment.getId());
    result.put("courseId", courseId);
    result.put("status", enrollment.getStatus());
    result.put("progressPercent", enrollment.getProgressPercent());
    return result;
  }

  @Transactional
  public Map<String, Object> updateLessonProgress(Long courseId, Long lessonId,
      Integer watchedSeconds, Boolean completed) {
    Long userId = AuthContext.userId();
    CourseLesson lesson = lessonMapper.selectById(lessonId);
    if (lesson == null) {
      throw BizException.notFound("课时不存在");
    }
    if (!courseId.equals(lesson.getCourseId())) {
      throw new BizException("课时不属于该课程");
    }
// 草稿和下架课不能写进度，不然猜 id 就能学未发布的课
    Course course = requireCourse(courseId);
    if (!Integer.valueOf(2).equals(course.getStatus())) {
      throw BizException.notFound("课程不存在或未上架");
    }
    Enrollment enrollment = ensureEnrollment(userId, courseId);

    LessonProgress progress = lessonProgressMapper.selectOne(Wrappers.<LessonProgress>lambdaQuery()
        .eq(LessonProgress::getUserId, userId)
        .eq(LessonProgress::getLessonId, lessonId)
        .last("LIMIT 1"));

// 只认客户端这次报的秒数，增幅不能超过真实流逝时间加 5 秒
    int safeWatchedSeconds = clampWatchedSeconds(watchedSeconds, lesson);
    int previousWatched = progress == null || progress.getWatchedSeconds() == null
        ? 0 : progress.getWatchedSeconds();
    int allowedGrowth = progress == null || progress.getUpdatedAt() == null
        ? FIRST_SAVE_SECONDS
        : (int) Math.max(FIRST_SAVE_SECONDS,
            Duration.between(progress.getUpdatedAt(), LocalDateTime.now()).getSeconds() + 5);
    int effectiveWatched = Math.min(safeWatchedSeconds, previousWatched + allowedGrowth);

    int othersWatched = lessonProgressMapper.sumWatchedSecondsInCourseExcluding(
        userId, courseId, lessonId);
    long elapsedSinceEnroll = enrollment.getStartedAt() == null
        ? 0 : Math.max(0, Duration.between(enrollment.getStartedAt(), LocalDateTime.now()).getSeconds());
    long courseBudget = elapsedSinceEnroll + COURSE_BUDGET_SLACK_SECONDS;
    effectiveWatched = (int) Math.min(effectiveWatched,
        Math.max(previousWatched, courseBudget - othersWatched));

    if (Boolean.TRUE.equals(completed)) {
      int required = minWatchSeconds(lesson);
      if (effectiveWatched < required) {
        throw new BizException("本节需要至少观看 " + required + " 秒才能标记完成（已记录 "
            + effectiveWatched + " 秒），请继续观看本节内容");
      }
    }
    int requiredSeconds = minWatchSeconds(lesson);
    boolean learned = Boolean.TRUE.equals(completed)
        || (requiredSeconds > 0 && effectiveWatched >= requiredSeconds);

    if (progress == null) {
      progress = new LessonProgress();
      progress.setUserId(userId);
      progress.setLessonId(lessonId);
      progress.setWatchedSeconds(effectiveWatched);
      progress.setIsCompleted(learned);
// 幂等插入，并发首次上报不会撞唯一键
      lessonProgressMapper.insertOrIgnore(userId, lessonId);
      lessonProgressMapper.update(null, Wrappers.<LessonProgress>lambdaUpdate()
          .eq(LessonProgress::getUserId, userId)
          .eq(LessonProgress::getLessonId, lessonId)
          .set(LessonProgress::getWatchedSeconds, effectiveWatched)
          .set(LessonProgress::getIsCompleted, learned)
// 显式写 updated_at，否则回写旧值不触发 ON UPDATE
          .set(LessonProgress::getUpdatedAt, LocalDateTime.now()));
    } else {
      progress.setWatchedSeconds(Math.max(previousWatched, effectiveWatched));
      if (learned) {
        progress.setIsCompleted(true);
      }
      progress.setUpdatedAt(LocalDateTime.now());
      lessonProgressMapper.updateById(progress);
    }

    long total = lessonMapper.countByCourse(courseId);
    long done = lessonProgressMapper.selectCount(Wrappers.<LessonProgress>lambdaQuery()
        .eq(LessonProgress::getUserId, userId)
        .eq(LessonProgress::getIsCompleted, true)
        .inSql(LessonProgress::getLessonId,
            "SELECT l.id FROM course_lesson l WHERE l.course_id = "
                + courseId));

    enrollment.setCompletedLessonCount((int) done);
// 百分比向下取整，199/200 显示 99%
    int percent = total == 0 ? 0 : (int) Math.floor(done * 100.0 / total);
    enrollment.setProgressPercent(Math.min(100, percent));
    enrollment.setLastStudiedAt(LocalDateTime.now());
// 一节没看完、也没留下时长，才算未开始
    boolean started = done > 0 || effectiveWatched > 0
        || (enrollment.getStudyHours() != null && enrollment.getStudyHours().signum() > 0);
    if (total > 0 && done >= total) {
      enrollment.setStatus(3);
      enrollment.setProgressPercent(100);
    } else {
      enrollment.setStatus(started ? 2 : 1);
    }
    enrollmentMapper.updateById(enrollment);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("courseId", courseId);
    result.put("lessonId", lessonId);
    result.put("completed", progress.getIsCompleted());
    result.put("watchedSeconds", progress.getWatchedSeconds());
    result.put("progressPercent", enrollment.getProgressPercent());
    result.put("completedLessonCount", enrollment.getCompletedLessonCount());
    result.put("totalLessonCount", total);
    result.put("status", enrollment.getStatus());
    return result;
  }


  public List<Map<String, Object>> categories() {
// 统计每个分类下的课程数，前端用来隐藏空分类
    Map<Long, Long> courseCounts = new HashMap<>();
    courseMapper.selectList(Wrappers.<Course>lambdaQuery()
            .select(Course::getCategoryId)
            .isNotNull(Course::getCategoryId)).forEach(c ->
        courseCounts.merge(c.getCategoryId(), 1L, Long::sum));
    return categoryMapper.selectList(Wrappers.<CourseCategory>lambdaQuery()
            .orderByAsc(CourseCategory::getSortNo)
            .orderByAsc(CourseCategory::getId)).stream()
        .map(c -> {
          Map<String, Object> item = new LinkedHashMap<>();
// id 是主键，code 是业务编码
          item.put("id", c.getId());
          item.put("code", c.getCode());
          item.put("label", c.getLabel());
          item.put("sortNo", c.getSortNo());
          item.put("courseCount", courseCounts.getOrDefault(c.getId(), 0L));
          return item;
        }).toList();
  }

/** 按名称建分类，已存在就直接返回 */
  @Transactional
  public Map<String, Object> createCategory(String label) {
    String name = label == null ? "" : label.trim();
    if (name.isEmpty()) {
      throw new BizException("分类名称不能为空");
    }
    if (name.length() > 64) {
      throw new BizException("分类名称不能超过 64 个字符");
    }
    CourseCategory existing = categoryMapper.selectOne(
        Wrappers.<CourseCategory>lambdaQuery().eq(CourseCategory::getLabel, name).last("limit 1"));
    if (existing != null) {
      return categoryItem(existing);
    }
// 中文名转拼音当 code，转不出来就退回 cat-N
    List<CourseCategory> all = categoryMapper.selectList(Wrappers.lambdaQuery());
    int maxSort = all.stream().map(CourseCategory::getSortNo).filter(java.util.Objects::nonNull)
        .mapToInt(Integer::intValue).max().orElse(0);
    java.util.Set<String> used = all.stream().map(CourseCategory::getCode)
        .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
    String code = uniqueCode(toPinyinCode(name), used);
    if (code == null) {
      int seq = 1;
      do {
        code = "cat-" + seq++;
      } while (used.contains(code));
    }
    CourseCategory created = new CourseCategory();
    created.setCode(code);
    created.setLabel(name);
    created.setSortNo(maxSort + 1);
    categoryMapper.insert(created);
    logService.record("course", "创建课程分类：" + name, "course_category", created.getId());
    return categoryItem(created);
  }

  private String toPinyinCode(String label) {
    if (label == null || label.isBlank()) {
      return null;
    }
    StringBuilder sb = new StringBuilder();
    for (char ch : label.toCharArray()) {
      if (ch < 128) {
// ASCII 只留字母数字，其余当分隔符
        if (Character.isLetterOrDigit(ch)) {
          sb.append(Character.toLowerCase(ch));
        } else if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '-') {
          sb.append('-');
        }
        continue;
      }
      try {
        String[] arr = PinyinHelper.toHanyuPinyinStringArray(ch, PINYIN_FORMAT);
        if (arr != null && arr.length > 0 && arr[0] != null) {
          sb.append(arr[0].toLowerCase());
        }
      } catch (BadHanyuPinyinOutputFormatCombination ignored) {
// 格式常量不会出错，这里只是给编译器看的
      }
    }
    String code = sb.toString().replaceAll("-{2,}", "-").replaceAll("^-|-$", "");
    return code.isEmpty() ? null : code;
  }

/** 从已占用的 code 里挑一个能用的，太长截断 */
  private String uniqueCode(String base, java.util.Set<String> used) {
    if (base == null) {
      return null;
    }
    String trimmed = base.length() > 24 ? base.substring(0, 24).replaceAll("-$", "") : base;
    if (!used.contains(trimmed)) {
      return trimmed;
    }
    for (int i = 2; i < 1000; i++) {
      String candidate = (trimmed.length() > 26 ? trimmed.substring(0, 26) : trimmed) + "-" + i;
      if (!used.contains(candidate)) {
        return candidate;
      }
    }
    return null;
  }

  private Map<String, Object> categoryItem(CourseCategory c) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", c.getId());
    item.put("code", c.getCode());
    item.put("label", c.getLabel());
    item.put("sortNo", c.getSortNo());
    return item;
  }

  public List<Map<String, Object>> instructors() {
    return instructorMapper.selectList(Wrappers.<Instructor>lambdaQuery()
            .orderByAsc(Instructor::getId)).stream()
        .map(this::toInstructorItem).toList();
  }

  @Transactional
  public Map<String, Object> createInstructor(Instructor request) {
    if (request.getName() == null || request.getName().isBlank()) {
      throw new BizException("讲师姓名不能为空");
    }
    request.setId(null);
    instructorMapper.insert(request);
    return toInstructorItem(request);
  }

  @Transactional
  public Map<String, Object> updateInstructor(Long id, Instructor request) {
    Instructor exists = instructorMapper.selectById(id);
    if (exists == null) {
      throw BizException.notFound("讲师不存在");
    }
    if (request.getName() != null) exists.setName(request.getName());
    if (request.getTitle() != null) exists.setTitle(request.getTitle());
    instructorMapper.updateById(exists);
    return toInstructorItem(exists);
  }

  @Transactional
  public void removeInstructor(Long id) {
    Instructor exists = instructorMapper.selectById(id);
    if (exists == null) {
      throw BizException.notFound("讲师不存在");
    }
    long used = courseMapper.selectCount(Wrappers.<Course>lambdaQuery()
        .eq(Course::getInstructorId, id));
    if (used > 0) {
      throw new BizException("该讲师仍有 " + used + " 门课程，无法删除");
    }
    instructorMapper.deleteById(id);
  }


  private Course requireCourse(Long id) {
    Course course = courseMapper.selectById(id);
    if (course == null) {
      throw BizException.notFound("课程不存在");
    }
    return course;
  }

  private void validateCourse(CourseSaveRequest request) {
    if (request.title() == null || request.title().isBlank()) {
      throw new BizException("课程标题不能为空");
    }
    if (request.categoryId() == null) {
      throw new BizException("请选择课程分类");
    }
    if (categoryMapper.selectById(request.categoryId()) == null) {
      throw new BizException("课程分类不存在");
    }
  }

  private String normalizeCourseCode(String raw) {
    String code = raw == null ? "" : raw.trim().replaceAll("[^\\p{L}\\p{N}_-]", "");
    if (code.isEmpty()) {
      return null;
    }
    return code.length() > 64 ? code.substring(0, 64) : code;
  }

  private void apply(Course course, CourseSaveRequest request) {
    if (request.title() != null) course.setTitle(request.title());
    if (request.courseCode() != null) course.setCourseCode(normalizeCourseCode(request.courseCode()));
    if (request.categoryId() != null) course.setCategoryId(request.categoryId());
    if (request.instructorId() != null) course.setInstructorId(request.instructorId());
    if (request.thumbnailUrl() != null) course.setThumbnailUrl(request.thumbnailUrl());
    if (request.summary() != null) course.setSummary(request.summary());
  }

  private int nextLessonSort(Long courseId) {
    List<CourseLesson> list = lessonMapper.selectList(Wrappers.<CourseLesson>lambdaQuery()
        .eq(CourseLesson::getCourseId, courseId));
    return list.stream().map(CourseLesson::getSortNo).filter(java.util.Objects::nonNull)
        .max(Comparator.naturalOrder()).orElse(0) + 1;
  }

  private Map<Long, Enrollment> enrollmentsOf(Long userId, List<Long> courseIds) {
    if (courseIds.isEmpty()) {
      return Map.of();
    }
    return enrollmentMapper.selectList(Wrappers.<Enrollment>lambdaQuery()
            .eq(Enrollment::getUserId, userId)
            .in(Enrollment::getCourseId, courseIds))
        .stream().collect(Collectors.toMap(Enrollment::getCourseId, Function.identity()));
  }

  private void applyEnrollment(Map<String, Object> item, Enrollment enrollment) {
    int progress = enrollment == null || enrollment.getProgressPercent() == null
        ? 0 : enrollment.getProgressPercent();
    Integer enrollStatus = enrollment == null ? null : enrollment.getStatus();
    item.put("progress", progress);
    item.put("progressPercent", progress);
    item.put("completedLessons", enrollment == null || enrollment.getCompletedLessonCount() == null
        ? 0 : enrollment.getCompletedLessonCount());
    item.put("lastStudied", enrollment == null || enrollment.getLastStudiedAt() == null
        ? null : relativeTime(enrollment.getLastStudiedAt()));
    item.put("lastStudiedAt", enrollment == null ? null : enrollment.getLastStudiedAt());
    item.put("studyHours", enrollment == null ? 0 : enrollment.getStudyHours());
    String status = enrollStatus == null || enrollStatus == 1 ? "not_started"
        : enrollStatus == 2 ? "studying" : "completed";
    item.put("status", status);
    item.put("statusLabel", statusLabel(enrollStatus));
    item.put("badge", badgeText(enrollment));
    item.put("badgeType", enrollStatus == null || enrollStatus == 1 ? "urgent"
        : enrollStatus == 2 ? "primary" : "success");
  }

  private String statusLabel(Object status) {
    int value = status instanceof Number number ? number.intValue() : 0;
    return switch (value) {
      case 2 -> "学习中";
      case 3 -> "已完成";
      default -> "未开始";
    };
  }

  private String badgeText(Enrollment enrollment) {
    if (enrollment == null) {
      return "未开始";
    }
    if (Integer.valueOf(3).equals(enrollment.getStatus())) {
      return "已结课";
    }
    if (Integer.valueOf(2).equals(enrollment.getStatus())) {
      return "学习中 · " + enrollment.getProgressPercent() + "%";
    }
    return "未开始";
  }

/** 第一次上报最多认这么多秒，免得进来就开始播的人卡住 */
  private static final int FIRST_SAVE_SECONDS = 5;

/** 判学完的最低观看秒数，课时再长也按它算 */
  private static final int MIN_WATCH_SECONDS = 30;

/** 课程级时长预算的缓冲，抵掉首帧和暂停的误差 */
  private static final int COURSE_BUDGET_SLACK_SECONDS = 120;

/** 单页最多返回多少条 */
  private static final int MAX_PAGE_SIZE = 200;

  private int clampWatchedSeconds(Integer watchedSeconds, CourseLesson lesson) {
    int value = watchedSeconds == null ? 0 : Math.max(0, watchedSeconds);
    Integer duration = lesson.getDurationSeconds();
    int upperBound = duration == null || duration <= 0 ? 86_400 : duration;
    return Math.min(value, upperBound);
  }

/** 判学完要看的秒数，没视频的课时不设门槛 */
  private int minWatchSeconds(CourseLesson lesson) {
    String videoUrl = lesson.getVideoUrl();
    if (videoUrl == null || videoUrl.isBlank()) {
      return 0;
    }
    Integer duration = lesson.getDurationSeconds();
    if (duration == null || duration <= 0) {
      return MIN_WATCH_SECONDS;
    }
    return Math.min(MIN_WATCH_SECONDS, Math.max(1, (int) Math.ceil(duration * 0.6)));
  }

  private String relativeTime(LocalDateTime time) {
    Duration duration = Duration.between(time, LocalDateTime.now());
    long minutes = Math.max(0, duration.toMinutes());
    if (minutes < 60) {
      return minutes + "分钟前";
    }
    if (minutes < 60 * 24) {
      return (minutes / 60) + "小时前";
    }
    return (minutes / (60 * 24)) + "天前";
  }

  private Map<String, Object> toAdminItem(Course course, CourseCategory category,
      Instructor instructor) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", course.getId());
    item.put("title", course.getTitle());
    item.put("courseCode", course.getCourseCode());
    item.put("categoryId", course.getCategoryId());
    item.put("category", category == null ? null : category.getCode());
    item.put("categoryCode", category == null ? null : category.getCode());
    item.put("categoryLabel", category == null ? null : category.getLabel());
    item.put("instructorId", course.getInstructorId());
    item.put("instructor", instructor == null ? null : toInstructorItem(instructor));
    item.put("thumbnail", course.getThumbnailUrl());
    item.put("thumbnailUrl", course.getThumbnailUrl());
    item.put("summary", course.getSummary());
    item.put("statusCode", course.getStatus());
    item.put("status", statusText(course.getStatus()));
    item.put("createdAt", course.getCreatedAt());
    item.put("updatedAt", course.getUpdatedAt());
    return item;
  }

  private Map<String, Object> toLearnerItem(Course course, CourseCategory category,
      Instructor instructor) {
    Map<String, Object> item = toAdminItem(course, category, instructor);
    item.put("instructor", instructor == null ? null : Map.of(
        "name", instructor.getName(),
        "title", instructor.getTitle() == null ? "" : instructor.getTitle()));
    item.put("status", "not_started");
    return item;
  }

  private String statusText(Integer status) {
    if (status == null) {
      return "草稿";
    }
    return switch (status) {
      case 2 -> "已上架";
      case 3 -> "已下架";
      default -> "草稿";
    };
  }

  private Map<String, Object> toInstructorItem(Instructor instructor) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", instructor.getId());
    item.put("name", instructor.getName());
    item.put("title", instructor.getTitle());
    return item;
  }

  public record CourseSaveRequest(String title, String courseCode, Long categoryId,
      Long instructorId, String thumbnailUrl, String summary, Integer status) {
  }

  public record LessonSaveRequest(String title, Integer durationSeconds, String videoUrl,
      Integer sortNo) {
  }
}
