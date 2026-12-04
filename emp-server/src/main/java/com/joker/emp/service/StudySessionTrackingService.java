package com.joker.emp.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joker.emp.common.BizException;
import com.joker.emp.entity.Course;
import com.joker.emp.entity.CourseLesson;
import com.joker.emp.entity.Enrollment;
import com.joker.emp.entity.StudySession;
import com.joker.emp.mapper.CourseLessonMapper;
import com.joker.emp.mapper.CourseMapper;
import com.joker.emp.mapper.EnrollmentMapper;
import com.joker.emp.mapper.StudySessionMapper;
import com.joker.emp.security.AuthContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudySessionTrackingService {

  private static final Duration SESSION_TTL = Duration.ofMinutes(10);
  private static final long MAX_HEARTBEAT_SECONDS = 30;
  /** 同一用户当前在累计时长的那一个学习会话。 */
  private static final String ACTIVE_KEY_PREFIX = "study:active:";
  private static final int ACTIVE_CLAIM_RETRY = 3;

  private final StringRedisTemplate redis;
  private final CourseLessonMapper lessonMapper;
  private final CourseMapper courseMapper;
  private final EnrollmentMapper enrollmentMapper;
  private final StudySessionMapper studySessionMapper;

  public StudySessionTrackingService(StringRedisTemplate redis, CourseLessonMapper lessonMapper,
      CourseMapper courseMapper,
      EnrollmentMapper enrollmentMapper,
      StudySessionMapper studySessionMapper) {
    this.redis = redis;
    this.lessonMapper = lessonMapper;
    this.courseMapper = courseMapper;
    this.enrollmentMapper = enrollmentMapper;
    this.studySessionMapper = studySessionMapper;
  }

  @Transactional
  public Map<String, Object> start(Long courseId, Long lessonId, String sessionId) {
    validateSessionId(sessionId);
    Long userId = AuthContext.userId();
    validateLesson(courseId, lessonId);
    ensureEnrollment(userId, courseId);

    String key = key(userId, sessionId);
    if (Boolean.TRUE.equals(redis.hasKey(key))) {
      throw new BizException("学习会话已存在");
    }
    claimActiveSession(userId, sessionId);

    LocalDateTime now = LocalDateTime.now();
    StudySession session = new StudySession();
    session.setUserId(userId);
    session.setCourseId(courseId);
    session.setLessonId(lessonId);
    session.setStartedAt(now);
    session.setDurationMinutes(BigDecimal.ZERO);
    studySessionMapper.insert(session);

    long nowMillis = System.currentTimeMillis();
    redis.opsForHash().putAll(key, Map.of(
        "studySessionId", String.valueOf(session.getId()),
        "courseId", String.valueOf(courseId),
        "lessonId", String.valueOf(lessonId),
        "lastHeartbeat", String.valueOf(nowMillis),
        "elapsedSeconds", "0"));
    redis.expire(key, SESSION_TTL);
    return Map.of("sessionId", sessionId, "startedAt", now.toString());
  }

  @Transactional
  public Map<String, Object> heartbeat(String sessionId) {
    Long userId = AuthContext.userId();
    String key = key(userId, sessionId);
    Map<Object, Object> state = redis.opsForHash().entries(key);
    if (state.isEmpty()) {
      throw new BizException("学习会话已过期，请重新开始学习");
    }

    long nowMillis = System.currentTimeMillis();
    long lastHeartbeat = value(state, "lastHeartbeat");
    long elapsed = value(state, "elapsedSeconds");
    long delta = Math.min(Math.max(0, (nowMillis - lastHeartbeat) / 1000),
        MAX_HEARTBEAT_SECONDS);
    long totalSeconds = elapsed + delta;
    redis.opsForHash().putAll(key, Map.of(
        "lastHeartbeat", String.valueOf(nowMillis),
        "elapsedSeconds", String.valueOf(totalSeconds)));
    redis.expire(key, SESSION_TTL);

    StudySession session = requireSession(state);
    persistDuration(session, totalSeconds);
    return Map.of("elapsedSeconds", totalSeconds);
  }

  @Transactional
  public Map<String, Object> stop(String sessionId) {
    Long userId = AuthContext.userId();
    String key = key(userId, sessionId);
    Map<Object, Object> state = redis.opsForHash().entries(key);
    if (state.isEmpty()) {
      return Map.of("elapsedSeconds", 0);
    }

    long nowMillis = System.currentTimeMillis();
    long lastHeartbeat = value(state, "lastHeartbeat");
    long elapsed = value(state, "elapsedSeconds");
    long delta = Math.min(Math.max(0, (nowMillis - lastHeartbeat) / 1000),
        MAX_HEARTBEAT_SECONDS);
    long totalSeconds = elapsed + delta;

    StudySession session = requireSession(state);
    persistDuration(session, totalSeconds);
    redis.delete(key);
    releaseActiveSession(userId, sessionId);
    return Map.of("elapsedSeconds", totalSeconds);
  }

  /**
   * 同一用户同一时刻只允许一个学习会话在累计时长。
   *
   * <p>多标签页同时开会话时，旧会话先落库再被新会话接管，保证「记入的学时」永远不超过真实流逝的时间；
   * 直接把旧会话丢掉会让学员白学，所以这里选择接管而不是拒绝。
   */
  private void claimActiveSession(Long userId, String sessionId) {
    String activeKey = ACTIVE_KEY_PREFIX + userId;
    for (int attempt = 0; attempt < ACTIVE_CLAIM_RETRY; attempt++) {
      Boolean claimed = redis.opsForValue().setIfAbsent(activeKey, sessionId, SESSION_TTL);
      if (Boolean.TRUE.equals(claimed)) {
        return;
      }
      String owner = redis.opsForValue().get(activeKey);
      if (owner == null) {
        continue;
      }
      if (owner.equals(sessionId)) {
        redis.expire(activeKey, SESSION_TTL);
        return;
      }
      finishSession(userId, owner);
      redis.delete(activeKey);
    }
    throw new BizException("学习会话正在另一个窗口进行，请先结束那边再开始学习");
  }

  private void finishSession(Long userId, String otherSessionId) {
    String key = key(userId, otherSessionId);
    Map<Object, Object> state = redis.opsForHash().entries(key);
    if (state.isEmpty()) {
      return;
    }
    long delta = Math.min(Math.max(0, (System.currentTimeMillis() - value(state, "lastHeartbeat")) / 1000),
        MAX_HEARTBEAT_SECONDS);
    long totalSeconds = value(state, "elapsedSeconds") + delta;
    StudySession session = studySessionMapper.selectById(value(state, "studySessionId"));
    if (session != null) {
      persistDuration(session, totalSeconds);
    }
    redis.delete(key);
  }

  private void releaseActiveSession(Long userId, String sessionId) {
    String activeKey = ACTIVE_KEY_PREFIX + userId;
    if (sessionId.equals(redis.opsForValue().get(activeKey))) {
      redis.delete(activeKey);
    }
  }

  private void validateLesson(Long courseId, Long lessonId) {
    CourseLesson lesson = lessonMapper.selectById(lessonId);
    if (lesson == null) {
      throw BizException.notFound("课时不存在");
    }
    if (!courseId.equals(lesson.getCourseId())) {
      throw new BizException("课时不属于该课程");
    }
    // 只有已上架课程才能开学习会话：否则草稿/下架课程也会被累加学时并自动生成选课记录。
    Course course = courseMapper.selectById(courseId);
    if (course == null || !Integer.valueOf(2).equals(course.getStatus())) {
      throw BizException.notFound("课程不存在或未上架");
    }
  }

  private void ensureEnrollment(Long userId, Long courseId) {
    // 幂等写入（ON DUPLICATE KEY UPDATE）：并发首写时先查后插会撞 uk_enrollment，
    // 整个事务回滚，学员看到的是「保存失败」。
    enrollmentMapper.insertOrIgnore(userId, courseId);
  }

  private void persistDuration(StudySession session, long elapsedSeconds) {
    BigDecimal minutes = BigDecimal.valueOf(elapsedSeconds)
        .divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP);
    session.setDurationMinutes(minutes);
    studySessionMapper.updateById(session);

    Enrollment enrollment = enrollmentMapper.selectOne(Wrappers.<Enrollment>lambdaQuery()
        .eq(Enrollment::getUserId, session.getUserId())
        .eq(Enrollment::getCourseId, session.getCourseId())
        .last("LIMIT 1"));
    if (enrollment != null) {
      BigDecimal totalMinutes = studySessionMapper.selectStudyMinutes(
          session.getUserId(), session.getCourseId());
      BigDecimal hours = totalMinutes.divide(BigDecimal.valueOf(60), 2,
          RoundingMode.HALF_UP);
      enrollment.setStudyHours(hours);
      enrollment.setLastStudiedAt(LocalDateTime.now());
      // 报名时是「未开始」，真的学出学时以后才升到「学习中」，否则看板「未开始」永远是 0。
      if (Integer.valueOf(1).equals(enrollment.getStatus()) && hours.signum() > 0) {
        enrollment.setStatus(2);
      }
      enrollmentMapper.updateById(enrollment);
    }
  }

  private StudySession requireSession(Map<Object, Object> state) {
    Long id = value(state, "studySessionId");
    StudySession session = studySessionMapper.selectById(id);
    if (session == null) {
      throw new BizException("学习记录不存在，请重新开始学习");
    }
    return session;
  }

  private long value(Map<Object, Object> state, String field) {
    Object raw = state.get(field);
    if (raw == null) {
      throw new BizException("学习会话数据无效，请重新开始学习");
    }
    return Long.parseLong(String.valueOf(raw));
  }

  private String key(Long userId, String sessionId) {
    validateSessionId(sessionId);
    return "study:session:" + userId + ":" + sessionId;
  }

  private void validateSessionId(String sessionId) {
    if (sessionId == null || sessionId.isBlank()) {
      throw new BizException("学习会话ID无效");
    }
    try {
      UUID.fromString(sessionId);
    } catch (IllegalArgumentException exception) {
      throw new BizException("学习会话ID无效");
    }
  }
}
