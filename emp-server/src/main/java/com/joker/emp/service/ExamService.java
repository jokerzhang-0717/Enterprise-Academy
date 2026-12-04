package com.joker.emp.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.joker.emp.common.BizException;
import com.joker.emp.common.Numbers;
import com.joker.emp.common.PageResult;
import com.joker.emp.entity.AttemptAnswer;
import com.joker.emp.entity.Exam;
import com.joker.emp.entity.ExamAssignment;
import com.joker.emp.entity.ExamAttempt;
import com.joker.emp.entity.ExamQuestion;
import com.joker.emp.entity.QuestionOption;
import com.joker.emp.entity.SysUser;
import com.joker.emp.mapper.AttemptAnswerMapper;
import com.joker.emp.mapper.ExamAssignmentMapper;
import com.joker.emp.mapper.ExamAttemptMapper;
import com.joker.emp.mapper.ExamMapper;
import com.joker.emp.mapper.QuestionOptionMapper;
import com.joker.emp.mapper.SysUserMapper;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExamService {

  private static final BigDecimal PASS_SCORE_FIXED = BigDecimal.valueOf(60);
  /** 考试结束后的交卷宽限：只为了让「最后几秒断线」的人还能交卷，过期不放行。 */
  private static final long LATE_SUBMIT_GRACE_MINUTES = 30;

  private final ExamMapper examMapper;
  private final ExamAssignmentMapper assignmentMapper;
  private final ExamAttemptMapper attemptMapper;
  private final AttemptAnswerMapper answerMapper;
  private final SysUserMapper userMapper;
  private final QuestionOptionMapper optionMapper;
  private final QuestionService questionService;
  private final OperationLogService logService;

  public ExamService(ExamMapper examMapper, ExamAssignmentMapper assignmentMapper,
      ExamAttemptMapper attemptMapper, AttemptAnswerMapper answerMapper,
      SysUserMapper userMapper, QuestionOptionMapper optionMapper,
      QuestionService questionService, OperationLogService logService) {
    this.examMapper = examMapper;
    this.assignmentMapper = assignmentMapper;
    this.attemptMapper = attemptMapper;
    this.answerMapper = answerMapper;
    this.userMapper = userMapper;
    this.optionMapper = optionMapper;
    this.questionService = questionService;
    this.logService = logService;
  }

  // ------------------------------------------------------------------ 管理端

  public PageResult<Map<String, Object>> page(long page, long size, String keyword,
      Integer status) {
    IPage<Map<String, Object>> result = examMapper.selectOverviewPage(new Page<>(page, size),
        keyword, status);
    List<Map<String, Object>> records = new ArrayList<>();
    for (Map<String, Object> row : result.getRecords()) {
      Map<String, Object> item = new LinkedHashMap<>(row);
      Long id = (long) Numbers.toInt(row.get("id"), 0);
      Exam exam = examMapper.selectById(id);
      if (exam != null) {
        autoAdvanceStatus(exam);
        item.put("organizer", exam.getOrganizer());
        item.put("startAt", exam.getStartAt());
        item.put("endAt", exam.getEndAt());
        item.put("durationMinutes", exam.getDurationMinutes());
        item.put("totalScore", exam.getTotalScore());
      }
      Object statusCode = exam != null ? exam.getStatus() : row.get("status");
      item.put("statusCode", statusCode);
      item.put("status", statusText(statusCode));
      records.add(item);
    }
    return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(), records);
  }

  public Map<String, Object> detail(Long id) {
    Exam exam = requireExam(id);
    // 详情页也要按时间窗推进状态，否则发布后刷新还写着「未开始」。
    autoAdvanceStatus(exam);
    Map<String, Object> item = toExamItem(exam);
    item.put("questions", questionService.list(id, null, null, false));
    item.put("assignments", assignmentMapper.selectAllByExam(id).size());
    long attempts = attemptMapper.selectCount(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, id));
    long graded = attemptMapper.selectCount(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, id)
        .in(ExamAttempt::getStatus, 3, 4));
    item.put("attemptCount", attempts);
    item.put("gradedCount", graded);
    return item;
  }

  @Transactional
  public Map<String, Object> create(ExamSaveRequest request) {
    validateSave(request, null);
    if (request.status() != null && request.status() != 1) {
      throw new BizException("新建考试只能保存为待发布状态");
    }
    Exam exam = new Exam();
    apply(exam, request);
    if (exam.getCode() == null || exam.getCode().isBlank()) {
      exam.setCode(generateExamCode());
    }
    exam.setStatus(request.status() == null ? 1 : request.status());
    exam.setDurationMinutes(request.durationMinutes() == null ? 60 : request.durationMinutes());
    exam.setTotalScore(request.totalScore() == null ? BigDecimal.valueOf(100) : request.totalScore());
    exam.setPassScore(PASS_SCORE_FIXED);
    exam.setCreatedBy(com.joker.emp.security.AuthContext.userId());
    examMapper.insert(exam);
    if (request.questionIds() != null) {
      updateQuestionSet(exam, request.questionIds());
    }
    logService.record("exam", "新增考试 " + exam.getTitle(), "exam", exam.getId());
    return detail(exam.getId());
  }

  @Transactional
  public Map<String, Object> update(Long id, ExamSaveRequest request) {
    Exam exam = requireExam(id);
    if (isExamSaveRequest(request)) {
      validateSave(request, id);
    } else if (request.passScore() != null
        && request.passScore().compareTo(PASS_SCORE_FIXED) != 0) {
      throw new BizException("及格分固定为 60 分，不支持自定义");
    }
    if (request.status() != null) {
      assertStatusTransition(exam, request.status());
    }
    if (request.questionIds() != null) {
      questionService.replaceExamQuestions(id, request.questionIds());
    }
    apply(exam, request);
    // 发布时间窗已经开始的考试，直接落到「进行中」，不要停在「未开始」让学员干等。
    if (request.status() != null) exam.setStatus(resolvePublishStatus(exam, request.status()));
    if (request.durationMinutes() != null) exam.setDurationMinutes(request.durationMinutes());
    // 已发布卷的满分由题目自动合计，防止通过「只提交 totalScore」把 100 分改成任意值
    // （那样及格分 60 就不再是 60% 的语义）。
    if (request.totalScore() != null) {
      if (isPublished(exam.getStatus())) {
        // 前端编辑表单会原样回传当前满分，等于当前值就忽略，改了才拒绝。
        if (request.totalScore().compareTo(exam.getTotalScore() == null
            ? BigDecimal.ZERO : exam.getTotalScore()) != 0) {
          throw new BizException("已发布试卷的满分由题目自动合计，不能手动修改；请到「组卷」调整题目");
        }
      } else {
        exam.setTotalScore(request.totalScore());
      }
    }
    exam.setPassScore(PASS_SCORE_FIXED);
    if (request.questionIds() != null) {
      exam.setTotalScore(totalQuestionScore(id));
      // 及格分固定 60：草稿卷允许总分暂时低于 60（发布时会强制 100 分），只在已发布状态严格校验。
      if (isPublished(exam.getStatus()) && exam.getPassScore() != null
          && exam.getPassScore().compareTo(exam.getTotalScore()) > 0) {
        throw new BizException("及格分不能超过试卷总分");
      }
    }
    if (request.status() != null) {
      validateStatus(id, exam.getStatus());
    }
    examMapper.updateById(exam);
    if (isPublished(exam.getStatus())) {
      assignToActiveLearners(id);
    }
    logService.record("exam", "更新考试 " + exam.getTitle(), "exam", id);
    return detail(id);
  }

  private void updateQuestionSet(Exam exam, List<Long> questionIds) {
    questionService.replaceExamQuestions(exam.getId(), questionIds);
    exam.setTotalScore(totalQuestionScore(exam.getId()));
    // 草稿卷可以先不足 60 分，发布时 validateStatus 会要求恰好 100 分
    if (isPublished(exam.getStatus()) && exam.getPassScore() != null
        && exam.getPassScore().compareTo(exam.getTotalScore()) > 0) {
      throw new BizException("及格分不能超过试卷总分");
    }
    examMapper.updateById(exam);
  }

  private BigDecimal totalQuestionScore(Long examId) {
    return questionService.questionsOf(examId).stream()
        .map(question -> question.getScore() == null ? BigDecimal.ZERO : question.getScore())
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  @Transactional
  public void remove(Long id) {
    Exam exam = requireExam(id);
    // 待评答卷必须先评完：阅卷入口挂在「考试管理」的这场考试上，卷删了入口就没了，
    // 待评卷会变成谁都找不到的死账。
    long pending = attemptMapper.selectCount(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, id)
        .eq(ExamAttempt::getStatus, 2));
    if (pending > 0) {
      throw new BizException("该考试还有 " + pending
          + " 份答卷待评分，请先在「阅卷」里完成评分后再删除");
    }
    // 已经有人作答的卷不能把题目退回公共题库：历史答卷里的题号解题干会跟着题库一起变，
    // 「成绩单上的第 3 题」和学员当时看到的第 3 题从此不是一道题。这种卷只逻辑删除考试本身。
    long attempts = attemptMapper.selectCount(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, id));
    int detached = attempts > 0 ? 0 : questionService.detachFromExam(id);
    // uk_exam_code 不随软删释放：编号不腾出来，以后建同编号的考试只会得到
    // 「数据约束校验失败」，看不出原因。
    Exam release = new Exam();
    release.setId(id);
    release.setCode(releaseExamCode(exam.getCode(), id));
    examMapper.updateById(release);
    examMapper.deleteById(id);
    logService.record("exam", "删除考试 " + exam.getTitle()
        + (detached > 0 ? "，退回题库题目 " + detached + " 道"
            : attempts > 0 ? "，保留 " + attempts + " 份答卷的题目快照" : ""), "exam", id);
  }

  /** 释放软删行的考试编号：「原编号#d{id}」，列宽 64。 */
  private String releaseExamCode(String code, Long id) {
    if (code == null || code.isBlank()) {
      return "DELETED-" + id;
    }
    String suffix = "#d" + id;
    int max = 64;
    return code.length() + suffix.length() <= max
        ? code + suffix : code.substring(0, max - suffix.length()) + suffix;
  }

  @Transactional
  public Map<String, Object> autoAssemble(Long id, AutoAssembleRequest request) {
    requireExam(id);
    AutoAssembleRequest safe = request == null ? new AutoAssembleRequest(null, null, null, null, null)
        : request;
    return questionService.autoAssemble(id,
        valueOrZero(safe.singleCount()), valueOrZero(safe.multipleCount()),
        valueOrZero(safe.judgeCount()), valueOrZero(safe.essayCount()),
        safe.targetScore() == null ? 100 : safe.targetScore());
  }

  private int valueOrZero(Integer value) {
    return value == null ? 0 : Math.max(value, 0);
  }

  @Transactional
  public void updateStatus(Long id, Integer status) {
    Exam exam = requireExam(id);
    assertStatusTransition(exam, status);
    Integer target = resolvePublishStatus(exam, status);
    validateStatus(id, target);
    Exam update = new Exam();
    update.setId(id);
    update.setStatus(target);
    examMapper.updateById(update);
    if (isPublished(target)) {
      assignToActiveLearners(id);
    }
    logService.record("exam", statusText(target) + "考试 " + exam.getTitle(), "exam", id);
  }

  /**
   * 发布（状态 2）时按时间窗决定真实状态：
   * 窗口已经开始且没过期 → 直接「进行中」(3)，只有还没到 startAt 才停在「未开始」(2)；
   * 窗口早就过期 → 拒绝发布，免得发出去显示「未开始」却永远进不去。
   */
  private Integer resolvePublishStatus(Exam exam, Integer target) {
    if (!Integer.valueOf(2).equals(target)) {
      return target;
    }
    LocalDateTime now = LocalDateTime.now();
    if (exam.getEndAt() != null && now.isAfter(exam.getEndAt())) {
      throw new BizException("考试时间窗已于 " + formatTime(exam.getEndAt())
          + " 结束，请先修改考试时间再发布");
    }
    if (exam.getStartAt() == null || !now.isBefore(exam.getStartAt())) {
      return 3;
    }
    return 2;
  }

  private String formatTime(LocalDateTime time) {
    return time == null ? "-"
        : java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(time);
  }

  /**
   * 状态机约束：已有答卷的考试不能退回草稿。
   * 之前 已发布 → 草稿 是单向可逆的，退回去以后 paper() 的「进行中答卷」豁免分支
   * 就变成永久后门——窗口关了也还能一直取题。
   */
  private void assertStatusTransition(Exam exam, Integer target) {
    if (target == null || exam.getStatus() == null || !Integer.valueOf(1).equals(target)) {
      return;
    }
    if (!isPublished(exam.getStatus())) {
      return;
    }
    long attempts = attemptMapper.selectCount(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, exam.getId()));
    if (attempts > 0) {
      throw new BizException("该考试已有 " + attempts + " 份答卷，不能退回草稿；如需重考请调整指派次数");
    }
  }

  private boolean isPublished(Integer status) {
    return status != null && (status == 2 || status == 3);
  }

  private void assignToActiveLearners(Long examId) {
    List<SysUser> learners = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
        .eq(SysUser::getRole, 1)
        .eq(SysUser::getAccountStatus, 1));
    if (learners.isEmpty()) {
      return;
    }

    List<Long> assignedUserIds = assignmentMapper.selectList(
        Wrappers.<ExamAssignment>lambdaQuery().eq(ExamAssignment::getExamId, examId))
        .stream().map(ExamAssignment::getUserId).toList();
    java.util.Set<Long> assigned = new java.util.HashSet<>(assignedUserIds);
    for (SysUser learner : learners) {
      if (assigned.add(learner.getId())) {
        ExamAssignment assignment = new ExamAssignment();
        assignment.setExamId(examId);
        assignment.setUserId(learner.getId());
        assignment.setStatus(1);
        assignment.setAttemptsAllowed(1);
        assignment.setAttemptsUsed(0);
        assignmentMapper.insert(assignment);
      }
    }
  }

  private void validateStatus(Long id, Integer status) {
    if (status == null || status < 1 || status > 4) {
      throw new BizException("考试状态不合法");
    }
    long questionCount = questionService.countByExam(id);
    if ((status == 2 || status == 3) && questionCount == 0) {
      throw new BizException("试卷还没有题目，无法发布");
    }
    // 草稿阶段允许先存半成品；真正发布时卷面必须恰好 100 分（及格分固定 60 依赖它）。
    if (status == 2 || status == 3) {
      BigDecimal total = totalQuestionScore(id);
      if (total.compareTo(BigDecimal.valueOf(100)) != 0) {
        throw new BizException("试卷总分必须恰好为 100 分才能发布，当前为 "
            + total.stripTrailingZeros().toPlainString() + " 分，请回到「组卷」补齐题目");
      }
    }
  }

  public PageResult<Map<String, Object>> assignments(Long examId, long page, long size,
      String keyword) {
    requireExam(examId);
    IPage<Map<String, Object>> result = assignmentMapper.selectByExam(new Page<>(page, size),
        examId, keyword);
    for (Map<String, Object> row : result.getRecords()) {
      row.put("statusLabel", assignmentStatusText(row.get("status")));
    }
    return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(),
        result.getRecords());
  }

  @Transactional
  public int assign(Long examId, AssignRequest request) {
    requireExam(examId);
    List<Long> userIds = request.userIds();
    if (userIds == null || userIds.isEmpty()) {
      userIds = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
              .eq(SysUser::getRole, 1)
              .eq(SysUser::getAccountStatus, 1))
          .stream().map(SysUser::getId).toList();
    }
    int created = 0;
    int kept = 0;
    // 指派 0 次等于把学员锁死：界面上是「待参加」，点进去永远「已达到允许的考试次数」。
    if (request.attemptsAllowed() != null && request.attemptsAllowed() < 1) {
      throw new BizException("允许考试次数至少为 1 次");
    }
    for (Long userId : userIds) {
      ExamAssignment exists = assignmentMapper.selectOne(Wrappers.<ExamAssignment>lambdaQuery()
          .eq(ExamAssignment::getExamId, examId)
          .eq(ExamAssignment::getUserId, userId)
          .last("LIMIT 1"));
      if (exists != null) {
        exists.setAttemptsAllowed(request.attemptsAllowed() == null
            ? exists.getAttemptsAllowed() : request.attemptsAllowed());
        exists.setDeadlineAt(request.deadlineAt() == null
            ? exists.getDeadlineAt() : request.deadlineAt());
        int used = exists.getAttemptsUsed() == null ? 0 : exists.getAttemptsUsed();
        /*
          已经考过的人不能被"重新指派"打回待参加，也不能顺手把已用次数清零：
          前者会让同一个人在「待参加」和「已完成」两套统计里同时存在，
          后者等于给无限次重考。想让人重考，把「允许次数」调大即可。
        */
        if (used == 0) {
          exists.setStatus(1);
          exists.setAttemptsUsed(0);
        } else {
          kept++;
        }
        assignmentMapper.updateById(exists);
      } else {
        ExamAssignment assignment = new ExamAssignment();
        assignment.setExamId(examId);
        assignment.setUserId(userId);
        assignment.setStatus(1);
        assignment.setAttemptsAllowed(request.attemptsAllowed() == null
            ? 1 : request.attemptsAllowed());
        assignment.setAttemptsUsed(0);
        assignment.setDeadlineAt(request.deadlineAt());
        assignmentMapper.insert(assignment);
        created++;
      }
    }
    logService.record("exam", "指派考试，新增 " + created + " 人"
        + (kept > 0 ? "，保留 " + kept + " 人的已考记录" : ""), "exam", examId);
    return created;
  }

  @Transactional
  public void unassign(Long examId, Long assignmentId) {
    ExamAssignment assignment = assignmentMapper.selectById(assignmentId);
    if (assignment == null || !examId.equals(assignment.getExamId())) {
      throw BizException.notFound("指派记录不存在");
    }
    assignmentMapper.deleteById(assignmentId);
  }

  public PageResult<Map<String, Object>> attempts(long page, long size, Long examId,
      Integer status, String keyword) {
    IPage<Map<String, Object>> result = attemptMapper.selectAdminPage(new Page<>(page, size),
        examId, status, keyword);
    for (Map<String, Object> row : result.getRecords()) {
      row.put("statusLabel", attemptStatusText(row.get("status")));
    }
    return PageResult.of(result.getTotal(), result.getCurrent(), result.getSize(),
        result.getRecords());
  }

  private void attachAnswerOptions(List<Map<String, Object>> answers, boolean withAnswer) {
    if (answers == null || answers.isEmpty()) {
      return;
    }
    List<Long> questionIds = answers.stream()
        .map(a -> a.get("questionId"))
        .filter(java.util.Objects::nonNull)
        .map(id -> ((Number) id).longValue())
        .distinct()
        .toList();
    if (questionIds.isEmpty()) {
      return;
    }
    Map<Long, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
    for (QuestionOption option : optionMapper.selectList(Wrappers.<QuestionOption>lambdaQuery()
        .in(QuestionOption::getQuestionId, questionIds)
        .orderByAsc(QuestionOption::getQuestionId)
        .orderByAsc(QuestionOption::getSortNo)
        .orderByAsc(QuestionOption::getOptionKey))) {
      Map<String, Object> opt = new LinkedHashMap<>();
      opt.put("key", option.getOptionKey());
      opt.put("text", option.getContent());
      if (withAnswer) {
        opt.put("explanation", option.getExplanation());
      }
      grouped.computeIfAbsent(option.getQuestionId(), k -> new java.util.ArrayList<>()).add(opt);
    }
    for (Map<String, Object> answer : answers) {
      Object qid = answer.get("questionId");
      Long id = qid == null ? null : ((Number) qid).longValue();
      answer.put("options", id == null ? List.of() : grouped.getOrDefault(id, List.of()));
    }
  }

  public Map<String, Object> attemptDetail(Long attemptId, Long userId, boolean withAnswer) {
    ExamAttempt attempt = attemptMapper.selectById(attemptId);
    if (attempt == null) {
      throw BizException.notFound("答卷不存在");
    }
    if (userId != null && !userId.equals(attempt.getUserId())) {
      throw BizException.forbidden("无权查看该答卷");
    }
    Exam exam = examMapper.selectByIdIncludingDeleted(attempt.getExamId());
    if (exam == null) {
      throw BizException.notFound("考试不存在");
    }
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", attempt.getId());
    item.put("examId", attempt.getExamId());
    item.put("examTitle", exam.getTitle());
    item.put("code", exam.getCode());
    item.put("userId", attempt.getUserId());
    SysUser user = userMapper.selectById(attempt.getUserId());
    item.put("userName", user == null ? null : user.getName());
    item.put("employeeNo", user == null ? null : user.getEmployeeNo());
    item.put("attemptNo", attempt.getAttemptNo());
    item.put("status", attempt.getStatus());
    item.put("statusLabel", attemptStatusText(attempt.getStatus()));
    item.put("startedAt", attempt.getStartedAt());
    item.put("submittedAt", attempt.getSubmittedAt());
    if (Integer.valueOf(1).equals(attempt.getStatus())) {
      item.put("remainingSeconds",
          remainingSeconds(attempt, exam, findAssignment(attempt.getExamId(), attempt.getUserId())));
    } else {
      item.put("remainingSeconds", attempt.getRemainingSeconds());
    }
    item.put("objectiveScore", attempt.getObjectiveScore());
    item.put("subjectiveScore", attempt.getSubjectiveScore());
    item.put("totalScore", attempt.getTotalScore());
    item.put("passScore", attempt.getPassScore());
    item.put("examTotalScore", exam.getTotalScore());
    item.put("answerVisible", withAnswer);
    item.put("isPassed", attempt.getIsPassed());
    item.put("wrongCount", attempt.getWrongCount());
    // 卷面总题数：成绩页冷启动（本地无缓存）时用它兜底，不能拿"已答题数"冒充
    item.put("questionCount", questionService.countByExam(attempt.getExamId()));
    item.put("gradedAt", attempt.getGradedAt());

    List<Map<String, Object>> answers = answerMapper.selectDetail(attemptId);
    attachAnswerOptions(answers, withAnswer);
    if (!withAnswer) {
      for (Map<String, Object> answer : answers) {
        answer.remove("correctAnswer");
        answer.remove("referenceAnswer");
        answer.remove("analysis");
      }
    }
    item.put("answers", answers);
    return item;
  }

  @Transactional
  public Map<String, Object> grade(Long attemptId, GradeRequest request) {
    ExamAttempt attempt = attemptMapper.selectById(attemptId);
    if (attempt == null) {
      throw BizException.notFound("答卷不存在");
    }
    if (attempt.getStatus() == null || attempt.getStatus() == 1) {
      throw new BizException("该答卷尚未交卷");
    }
    if (Integer.valueOf(3).equals(attempt.getStatus())) {
      throw new BizException("该答卷已评分，不能重复评分");
    }
    Map<Long, ExamQuestion> examQuestions = questionService.questionsOf(attempt.getExamId())
        .stream().collect(Collectors.toMap(ExamQuestion::getId, Function.identity()));
    BigDecimal maxSubjective = examQuestions.values().stream()
        .filter(q -> Integer.valueOf(4).equals(q.getType()))
        .map(q -> q.getScore() == null ? BigDecimal.ZERO : q.getScore())
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal subjective = BigDecimal.ZERO;
    boolean scoredByAnswer = request.answers() != null && !request.answers().isEmpty();
    if (scoredByAnswer) {
      for (AnswerGrade grade : request.answers()) {
        AttemptAnswer answer = null;
        if (grade.answerId() != null) {
          answer = answerMapper.selectById(grade.answerId());
          if (answer != null && !attemptId.equals(answer.getAttemptId())) {
            answer = null;
          }
        }
        if (answer == null && grade.questionId() != null
            && questionService.existsInExam(attempt.getExamId(), grade.questionId())) {
          answer = answerMapper.selectOne(Wrappers.<AttemptAnswer>lambdaQuery()
              .eq(AttemptAnswer::getAttemptId, attemptId)
              .eq(AttemptAnswer::getQuestionId, grade.questionId())
              .last("LIMIT 1"));
          if (answer == null) {
            answer = new AttemptAnswer();
            answer.setAttemptId(attemptId);
            answer.setQuestionId(grade.questionId());
            answer.setAnsweredAt(LocalDateTime.now());
            answerMapper.insert(answer);
          }
        }
        if (answer == null) {
          continue;
        }
        ExamQuestion question = answer.getQuestionId() == null
            ? null : examQuestions.get(answer.getQuestionId());
        if (question == null || !Integer.valueOf(4).equals(question.getType())) {
          throw new BizException("只能对应用题评分");
        }
        BigDecimal score = grade.scoreGained() == null ? BigDecimal.ZERO : grade.scoreGained();
        BigDecimal questionMax = question.getScore() == null ? BigDecimal.ZERO : question.getScore();
        if (score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(questionMax) > 0) {
          throw new BizException("单题评分需在 0 到 "
              + questionMax.stripTrailingZeros().toPlainString() + " 分之间");
        }
        answer.setScoreGained(score);
        answerMapper.updateById(answer);
      }
      subjective = subjectiveTotal(attemptId, examQuestions);
      if (subjective.compareTo(maxSubjective) > 0) {
        throw new BizException("主观题得分合计超出上限 "
            + maxSubjective.stripTrailingZeros().toPlainString() + " 分");
      }
      assertAllSubjectiveGraded(attemptId, examQuestions);
    } else if (maxSubjective.compareTo(BigDecimal.ZERO) > 0) {
      // 卷面有主观题时必须逐题评分：只给一个"主观题总分"既不落库、也无法追溯每题得分，
      // 评完就把答卷锁成"已评分"，管理员再也无法返工。
      long subjectiveCount = examQuestions.values().stream()
          .filter(q -> Integer.valueOf(4).equals(q.getType())).count();
      throw new BizException("请逐题填写主观题得分：卷面有 " + subjectiveCount
          + " 道主观题，合计 " + maxSubjective.stripTrailingZeros().toPlainString() + " 分");
    } else {
      // 卷面没有主观题：既没逐题评分也不会漏评，主观题按 0 分处理。
      subjective = BigDecimal.ZERO;
    }
    BigDecimal objective = attempt.getObjectiveScore() == null
        ? BigDecimal.ZERO : attempt.getObjectiveScore();
    BigDecimal total = objective.add(subjective);
    BigDecimal passScore = attempt.getPassScore() == null
        ? BigDecimal.valueOf(60) : attempt.getPassScore();

    // 条件更新：两个管理员同时评分时，只有一个能把答卷从"待评分"改成"已评分"，
    // 另一个必须失败，避免后提交的分数静默覆盖前一个。
    int updated = attemptMapper.update(null, Wrappers.<ExamAttempt>lambdaUpdate()
        .eq(ExamAttempt::getId, attemptId)
        .eq(ExamAttempt::getStatus, 2)
        .set(ExamAttempt::getSubjectiveScore, subjective)
        .set(ExamAttempt::getTotalScore, total)
        .set(ExamAttempt::getIsPassed, total.compareTo(passScore) >= 0)
        .set(ExamAttempt::getStatus, 3)
        .set(ExamAttempt::getGradedAt, LocalDateTime.now()));
    if (updated == 0) {
      throw new BizException("该答卷已评分，不能重复评分");
    }
    attempt.setSubjectiveScore(subjective);
    attempt.setTotalScore(total);
    attempt.setIsPassed(total.compareTo(passScore) >= 0);
    attempt.setStatus(3);

    ExamAssignment assignment = assignmentMapper.selectOne(
        Wrappers.<ExamAssignment>lambdaQuery()
            .eq(ExamAssignment::getExamId, attempt.getExamId())
            .eq(ExamAssignment::getUserId, attempt.getUserId())
            .last("LIMIT 1"));
    if (assignment != null) {
      assignment.setStatus(2);
      assignmentMapper.updateById(assignment);
    }
    logService.record("exam", "评分答卷 #" + attemptId + "，总分 " + total, "attempt", attemptId);
    return attemptDetail(attemptId, null, true);
  }

  /**
   * 状态由时间窗自动推导，手动状态只用来「提前结束」(4) 或「撤回」(1)：
   * <ul>
   *   <li>2 且已到 start_at → 3 进行中</li>
   *   <li>2 或 3 且已过 end_at → 4 已结束</li>
   * </ul>
   */
  private Integer autoAdvanceStatus(Exam exam) {
    Integer status = exam.getStatus();
    if (status == null
        || (!Integer.valueOf(2).equals(status) && !Integer.valueOf(3).equals(status))) {
      return status;
    }
    LocalDateTime now = LocalDateTime.now();
    Integer next = null;
    if (exam.getEndAt() != null && now.isAfter(exam.getEndAt())) {
      next = 4;
    } else if (Integer.valueOf(2).equals(status)
        && (exam.getStartAt() == null || !now.isBefore(exam.getStartAt()))) {
      next = 3;
    }
    if (next != null) {
      Exam update = new Exam();
      update.setId(exam.getId());
      update.setStatus(next);
      examMapper.updateById(update);
      exam.setStatus(next);
    }
    return exam.getStatus();
  }

  // ------------------------------------------------------------------ 学员端

  public Map<String, Object> myExams() {
    Long userId = com.joker.emp.security.AuthContext.userId();
    List<Map<String, Object>> assignments = examMapper.selectAssignments(userId);
    for (Map<String, Object> item : assignments) {
      Integer examStatus = Numbers.toInteger(item.get("status"));
      if (Integer.valueOf(2).equals(examStatus)) {
        Exam exam = examMapper.selectById(Numbers.toLong(item.get("examId")));
        if (exam != null) {
          examStatus = autoAdvanceStatus(exam);
          item.put("status", examStatus);
        }
      }
      Integer assignmentStatus = Numbers.toInteger(item.get("assignmentStatus"));
      item.put("statusCode", examStatus);
      item.put("examStatusCode", examStatus);
      item.put("examStatus", statusText(examStatus));
      item.put("assignmentStatusCode", assignmentStatus);
      item.put("status", assignmentStatusText(assignmentStatus));
      item.put("statusLabel", assignmentStatusText(assignmentStatus));
      item.put("timeWindow", timeWindow(item.get("startAt"), item.get("endAt")));
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("assignments", assignments);
    result.put("metrics", metrics(userId));
    result.put("past", pastAttempts(userId));
    return result;
  }

  public Map<String, Object> metrics(Long userId) {
    Map<String, Object> metrics = examMapper.selectMetrics(userId);
    if (metrics == null) {
      metrics = new LinkedHashMap<>();
      metrics.put("pendingCount", 0);
      metrics.put("inProgressCount", 0);
      metrics.put("finishedCount", 0);
      metrics.put("avgPastScore", null);
      metrics.put("passRate", null);
    }
    return metrics;
  }

  public List<Map<String, Object>> pastAttempts(Long userId) {
    List<Map<String, Object>> rows = examMapper.selectPastAttempts(userId);
    for (Map<String, Object> row : rows) {
      boolean pendingReview = Integer.valueOf(2).equals(Numbers.toInteger(row.get("status")));
      row.put("pendingReview", pendingReview);
      row.put("statusLabel", attemptStatusText(row.get("status")));
      row.put("completionDate", row.get("submittedAt"));
      row.put("score", pendingReview ? row.get("objectiveScore") : row.get("totalScore"));
    }
    return rows;
  }

  public Map<String, Object> paper(Long examId) {
    Long userId = com.joker.emp.security.AuthContext.userId();
    Exam exam = requireExam(examId);
    autoAdvanceStatus(exam);
    ExamAssignment assignment = assignmentMapper.selectOne(Wrappers.<ExamAssignment>lambdaQuery()
        .eq(ExamAssignment::getExamId, examId)
        .eq(ExamAssignment::getUserId, userId)
        .last("LIMIT 1"));
    if (assignment == null) {
      throw BizException.forbidden("你没有被指派参加该考试");
    }
    ExamAttempt inProgress = attemptMapper.selectOne(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, examId)
        .eq(ExamAttempt::getUserId, userId)
        .eq(ExamAttempt::getStatus, 1)
        .orderByDesc(ExamAttempt::getId)
        .last("LIMIT 1"));
 
    if (inProgress == null) {
      if (!Integer.valueOf(3).equals(exam.getStatus())) {
        throw new BizException("该考试当前未开放");
      }
      LocalDateTime now = LocalDateTime.now();
      if (exam.getStartAt() != null && now.isBefore(exam.getStartAt())) {
        throw new BizException("考试尚未开始");
      }
      if (exam.getEndAt() != null && now.isAfter(exam.getEndAt())) {
        throw new BizException("考试已结束");
      }
      if (assignment.getDeadlineAt() != null && now.isAfter(assignment.getDeadlineAt())) {
        throw new BizException("已超过考试截止时间");
      }
      int allowed = assignment.getAttemptsAllowed() == null ? 1 : assignment.getAttemptsAllowed();
      int used = assignment.getAttemptsUsed() == null ? 0 : assignment.getAttemptsUsed();
      if (used >= allowed) {
        throw new BizException("已达到允许的考试次数");
      }
    } else if (exam.getEndAt() != null && LocalDateTime.now()
        .isAfter(exam.getEndAt().plusMinutes(LATE_SUBMIT_GRACE_MINUTES))) {
      // 有进行中答卷时放行是为了「窗口关了还能交卷」，但只能是宽限期内；
      // 否则一份没交的答卷会让这份卷子永久可读写。
      throw new BizException("考试已结束超过 " + LATE_SUBMIT_GRACE_MINUTES
          + " 分钟，答卷已超过交卷时限，请联系管理员");
    }
    Map<String, Object> item = toExamItem(exam);
    item.put("assignment", assignment);
    item.put("questionCount", questionService.countByExam(examId));
    item.put("questions", questionService.learnerQuestions(examId));
    item.put("attempt", inProgress);
    return item;
  }

  @Transactional
  public Map<String, Object> start(Long examId) {
    Long userId = com.joker.emp.security.AuthContext.userId();
    Exam exam = requireExam(examId);
    autoAdvanceStatus(exam);
    if (!Integer.valueOf(3).equals(exam.getStatus())) {
      throw new BizException("该考试当前未开放");
    }
    LocalDateTime now = LocalDateTime.now();
    if (exam.getStartAt() != null && now.isBefore(exam.getStartAt())) {
      throw new BizException("考试尚未开始");
    }
    if (exam.getEndAt() != null && now.isAfter(exam.getEndAt())) {
      throw new BizException("考试已结束");
    }
    ExamAssignment assignment = findAssignment(examId, userId);
    if (assignment == null) {
      throw BizException.forbidden("你没有被指派参加该考试");
    }
    if (assignment.getDeadlineAt() != null && now.isAfter(assignment.getDeadlineAt())) {
      throw new BizException("已超过考试截止时间");
    }
    ExamAttempt inProgress = attemptMapper.selectOne(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, examId)
        .eq(ExamAttempt::getUserId, userId)
        .eq(ExamAttempt::getStatus, 1)
        .orderByDesc(ExamAttempt::getId)
        .last("LIMIT 1"));
    if (inProgress != null) {
      int remaining = remainingSeconds(inProgress, exam, assignment);
      if (!Integer.valueOf(remaining).equals(inProgress.getRemainingSeconds())) {
        ExamAttempt update = new ExamAttempt();
        update.setId(inProgress.getId());
        update.setRemainingSeconds(remaining);
        attemptMapper.updateById(update);
        inProgress.setRemainingSeconds(remaining);
      }
      rotateAttemptSession(inProgress);
      return attemptPayload(inProgress, exam);
    }
    int allowed = assignment.getAttemptsAllowed() == null ? 1 : assignment.getAttemptsAllowed();
    int used = assignment.getAttemptsUsed() == null ? 0 : assignment.getAttemptsUsed();
    if (used >= allowed) {
      throw new BizException("已达到允许的考试次数");
    }
    if (questionService.countByExam(examId) == 0) {
      throw new BizException("该考试尚未配置试题，请联系管理员完成组卷");
    }
    ExamAttempt attempt = new ExamAttempt();
    attempt.setExamId(examId);
    attempt.setUserId(userId);
    attempt.setAttemptNo(nextAttemptNo(examId, userId));
    attempt.setStatus(1);
    attempt.setStartedAt(now);
    int remaining = remainingSeconds(attempt, exam, assignment);
    if (remaining <= 0) {
      throw new BizException("考试时间已结束");
    }
    attempt.setRemainingSeconds(remaining);
    attempt.setPassScore(exam.getPassScore());
    attempt.setWrongCount(0);
    attempt.setSessionId(newAttemptSession());
    attemptMapper.insert(attempt);
    return attemptPayload(attempt, exam);
  }

  @Transactional
  public Map<String, Object> saveAnswer(Long attemptId, AnswerSaveRequest request) {
    Long userId = com.joker.emp.security.AuthContext.userId();
    ExamAttempt attempt = requireOwnAttempt(attemptId, userId);
    if (!Integer.valueOf(1).equals(attempt.getStatus())) {
      throw new BizException("答卷已提交，无法继续作答");
    }
    assertAttemptSession(attempt, request.examSessionId());
    Exam exam = requireExam(attempt.getExamId());
    ExamAssignment assignment = findAssignment(attempt.getExamId(), userId);
    int remaining = remainingSeconds(attempt, exam, assignment);
    if (remaining <= 0) {
      throw new BizException("考试时间已结束，请提交答卷");
    }
    if (!questionService.existsInExam(attempt.getExamId(), request.questionId())) {
      throw BizException.notFound("题目不属于该考试");
    }
    AttemptAnswer answer = answerMapper.selectOne(Wrappers.<AttemptAnswer>lambdaQuery()
        .eq(AttemptAnswer::getAttemptId, attemptId)
        .eq(AttemptAnswer::getQuestionId, request.questionId())
        .last("LIMIT 1"));
    String selected = request.selectedKeys() == null ? null
        : normalizeKeys(request.selectedKeys());
    if (answer == null) {
      answer = new AttemptAnswer();
      answer.setAttemptId(attemptId);
      answer.setQuestionId(request.questionId());
      answer.setSelectedKeys(selected);
      answer.setAnswerText(request.answerText());
      answer.setIsFlagged(Boolean.TRUE.equals(request.flagged()));
      answer.setAnsweredAt(LocalDateTime.now());
      answerMapper.insert(answer);
    } else {
      answer.setSelectedKeys(selected);
      answer.setAnswerText(request.answerText());
      if (request.flagged() != null) {
        answer.setIsFlagged(request.flagged());
      }
      answer.setAnsweredAt(LocalDateTime.now());
      answerMapper.updateById(answer);
    }
    ExamAttempt remainingUpdate = new ExamAttempt();
    remainingUpdate.setId(attempt.getId());
    remainingUpdate.setRemainingSeconds(remaining);
    attemptMapper.updateById(remainingUpdate);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("answerId", answer.getId());
    result.put("questionId", answer.getQuestionId());
    result.put("selectedKeys", answer.getSelectedKeys());
    result.put("answerText", answer.getAnswerText());
    result.put("remainingSeconds", remaining);
    return result;
  }

  @Transactional
  public Map<String, Object> submit(Long attemptId) {
    Long userId = com.joker.emp.security.AuthContext.userId();
    ExamAttempt attempt = requireOwnAttempt(attemptId, userId);
    submitAttempt(attempt);
    // 交卷后不立即下发答案，避免同场次多人考试时答案外传；
    // 待考试结束（end_at 已过或状态为已结束）后学员才能看到解析
    return attemptDetail(attemptId, userId, answerVisibleFor(attempt.getExamId()));
  }

  /**
   * 超时自动交卷：定时任务按考生已经保存的答案强制交卷（与手动交卷同一套判分逻辑）。
   *
   * <p>不补这一步的话，考生关掉浏览器、不点「提交试卷」，答卷会永远停在「作答中」：
   * 他不能重开（允许次数已经算过），管理员也评不了分，列表里留一条永远处理不掉的记录。
   */
  @Transactional
  public boolean autoSubmit(Long attemptId) {
    ExamAttempt attempt = attemptMapper.selectById(attemptId);
    if (attempt == null || !Integer.valueOf(1).equals(attempt.getStatus())) {
      return false;
    }
    submitAttempt(attempt);
    logService.record("exam", "答卷 #" + attemptId + " 超时自动交卷", "attempt", attemptId);
    return true;
  }

  /** 已经过了交卷时间、却仍然停在「作答中」的答卷（给定时任务扫描用）。 */
  public List<Long> expiredAttemptIds(int limit) {
    List<ExamAttempt> running = attemptMapper.selectList(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getStatus, 1)
        .orderByAsc(ExamAttempt::getId)
        .last("LIMIT " + Math.max(1, limit)));
    List<Long> expired = new ArrayList<>();
    for (ExamAttempt attempt : running) {
      Exam exam = examMapper.selectByIdIncludingDeleted(attempt.getExamId());
      if (exam == null) {
        continue;
      }
      ExamAssignment assignment = findAssignment(attempt.getExamId(), attempt.getUserId());
      if (remainingSeconds(attempt, exam, assignment) <= 0) {
        expired.add(attempt.getId());
      }
    }
    return expired;
  }

  /** 手动交卷与超时自动交卷共用的判分 + 落库逻辑。 */
  private void submitAttempt(ExamAttempt attempt) {
    Long attemptId = attempt.getId();
    if (!Integer.valueOf(1).equals(attempt.getStatus())) {
      throw new BizException("该答卷已提交");
    }
    List<ExamQuestion> questions = questionService.questionsOf(attempt.getExamId());
    Map<Long, AttemptAnswer> answers = answerMapper.selectList(
            Wrappers.<AttemptAnswer>lambdaQuery()
                .eq(AttemptAnswer::getAttemptId, attemptId))
        .stream().collect(Collectors.toMap(AttemptAnswer::getQuestionId, Function.identity()));

    BigDecimal objective = BigDecimal.ZERO;
    BigDecimal subjectiveExisting = BigDecimal.ZERO;
    int wrong = 0;
    boolean hasSubjective = false;
    for (ExamQuestion question : questions) {
      AttemptAnswer answer = answers.get(question.getId());
      if (question.getType() != null && question.getType() == 4) {
        hasSubjective = true;
        if (answer != null && answer.getScoreGained() != null) {
          subjectiveExisting = subjectiveExisting.add(answer.getScoreGained());
        }
        continue;
      }
      if (answer == null) {
        wrong++;
        continue;
      }
      boolean correct = answer.getSelectedKeys() != null
          && question.getCorrectAnswer() != null
          && normalizeKeys(answer.getSelectedKeys())
              .equals(normalizeKeys(question.getCorrectAnswer()));
      answer.setScoreGained(correct
          ? (question.getScore() == null ? BigDecimal.ZERO : question.getScore())
          : BigDecimal.ZERO);
      if (answer.getAnsweredAt() == null) {
        answer.setAnsweredAt(LocalDateTime.now());
      }
      answerMapper.updateById(answer);
      if (correct) {
        objective = objective.add(answer.getScoreGained());
      } else {
        wrong++;
      }
    }

    BigDecimal passScore = attempt.getPassScore() == null
        || attempt.getPassScore().compareTo(BigDecimal.ZERO) == 0
        ? defaultPassScore(attempt.getExamId())
        : attempt.getPassScore();
    attempt.setObjectiveScore(objective);
    attempt.setSubjectiveScore(subjectiveExisting);
    attempt.setTotalScore(objective.add(subjectiveExisting));
    attempt.setWrongCount(wrong);
    attempt.setSubmittedAt(LocalDateTime.now());
    attempt.setRemainingSeconds(0);
    attempt.setStatus(hasSubjective ? 2 : 3);
    if (!hasSubjective) {
      attempt.setIsPassed(attempt.getTotalScore().compareTo(passScore) >= 0);
      attempt.setGradedAt(LocalDateTime.now());
    }
    // 幂等保护：以 status=1（作答中）为条件更新，并发的第二次交卷只会有一条落库，
    // 否则重复点击"提前交卷"会把 attempts_used 加两次。
    int updated = attemptMapper.update(null, Wrappers.<ExamAttempt>lambdaUpdate()
        .eq(ExamAttempt::getId, attemptId)
        .eq(ExamAttempt::getStatus, 1)
        .set(ExamAttempt::getObjectiveScore, attempt.getObjectiveScore())
        .set(ExamAttempt::getSubjectiveScore, attempt.getSubjectiveScore())
        .set(ExamAttempt::getTotalScore, attempt.getTotalScore())
        .set(ExamAttempt::getWrongCount, attempt.getWrongCount())
        .set(ExamAttempt::getSubmittedAt, attempt.getSubmittedAt())
        .set(ExamAttempt::getRemainingSeconds, 0)
        .set(ExamAttempt::getStatus, attempt.getStatus())
        .set(ExamAttempt::getIsPassed, attempt.getIsPassed())
        .set(ExamAttempt::getGradedAt, attempt.getGradedAt()));
    if (updated == 0) {
      throw new BizException("该答卷已提交");
    }

    ExamAssignment assignment = assignmentMapper.selectOne(Wrappers.<ExamAssignment>lambdaQuery()
        .eq(ExamAssignment::getExamId, attempt.getExamId())
        .eq(ExamAssignment::getUserId, attempt.getUserId())
        .last("LIMIT 1"));
    if (assignment != null) {
      assignment.setAttemptsUsed((assignment.getAttemptsUsed() == null
          ? 0 : assignment.getAttemptsUsed()) + 1);
      assignment.setStatus(2);
      assignmentMapper.updateById(assignment);
    }
  }

  /** 及格分兜底：答卷快照里没有分值时取考试配置；考试已被删除/未配置时回落到 60 分。 */
  private BigDecimal defaultPassScore(Long examId) {
    Exam exam = examId == null ? null : examMapper.selectById(examId);
    if (exam == null || exam.getPassScore() == null) {
      return BigDecimal.valueOf(60);
    }
    return exam.getPassScore();
  }

  public Map<String, Object> myAttempt(Long attemptId) {
    Long userId = com.joker.emp.security.AuthContext.userId();
    ExamAttempt attempt = requireOwnAttempt(attemptId, userId);
    if (Integer.valueOf(1).equals(attempt.getStatus())) {
      // 仍在作答：既不给答案，也不给解析。
      // 断点续考等于重新进入考场，会话 ID 跟着换一把，旧标签页从此写不进答案。
      String sessionId = rotateAttemptSession(attempt);
      Map<String, Object> detail = attemptDetail(attemptId, userId, false);
      detail.put("examSessionId", sessionId);
      return detail;
    }
    return attemptDetail(attemptId, userId, answerVisibleFor(attempt.getExamId()));
  }

  /**
   * 学员端能否看到答案与解析：考试结束（end_at 已过）或状态为「已结束」时才开放。
   * 未设置 end_at 的考试视为长期进行中，不开放答案。
   */
  private boolean answerVisibleFor(Long examId) {
    if (examId == null) {
      return false;
    }
    Exam exam = examMapper.selectByIdIncludingDeleted(examId);
    if (exam == null) {
      return false;
    }
    if (Integer.valueOf(4).equals(exam.getStatus())) {
      return true;
    }
    LocalDateTime endAt = exam.getEndAt();
    return endAt != null && !LocalDateTime.now().isBefore(endAt);
  }

  // ------------------------------------------------------------------ 内部

  private Map<String, Object> attemptPayload(ExamAttempt attempt, Exam exam) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("attemptId", attempt.getId());
    item.put("examId", attempt.getExamId());
    item.put("attemptNo", attempt.getAttemptNo());
    item.put("status", attempt.getStatus());
    item.put("startedAt", attempt.getStartedAt());
    item.put("examSessionId", attempt.getSessionId());
    item.put("remainingSeconds",
        remainingSeconds(attempt, exam, findAssignment(attempt.getExamId(), attempt.getUserId())));
    item.put("durationMinutes", exam.getDurationMinutes());
    item.put("totalScore", exam.getTotalScore());
    item.put("passScore", exam.getPassScore());
    item.put("questions", questionService.learnerQuestions(attempt.getExamId()));
    item.put("answers", answerMapper.selectDetail(attempt.getId()).stream()
        .peek(a -> {
          a.remove("correctAnswer");
          a.remove("referenceAnswer");
          a.remove("analysis");
        }).toList());
    return item;
  }

  private ExamAssignment findAssignment(Long examId, Long userId) {
    return assignmentMapper.selectOne(Wrappers.<ExamAssignment>lambdaQuery()
        .eq(ExamAssignment::getExamId, examId)
        .eq(ExamAssignment::getUserId, userId)
        .last("LIMIT 1"));
  }

  /**
   * 第几次作答：取该学员在该考试里已有的最大场次 +1。
   * 不能再用 attempts_used + 1：重新指派会把 attempts_used 清零，
   * 再取 1 会撞上 exam_attempt 的唯一索引 uk_attempt_no(exam_id,user_id,attempt_no)。
   */
  private int nextAttemptNo(Long examId, Long userId) {
    ExamAttempt last = attemptMapper.selectOne(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, examId)
        .eq(ExamAttempt::getUserId, userId)
        .isNotNull(ExamAttempt::getAttemptNo)
        .orderByDesc(ExamAttempt::getAttemptNo)
        .last("LIMIT 1"));
    return last == null || last.getAttemptNo() == null ? 1 : last.getAttemptNo() + 1;
  }

  /** 汇总某份答卷里所有主观题（type=4）已得分，作为主观题总分。 */
  private BigDecimal subjectiveTotal(Long attemptId, Map<Long, ExamQuestion> examQuestions) {
    List<AttemptAnswer> answers = answerMapper.selectList(
        Wrappers.<AttemptAnswer>lambdaQuery().eq(AttemptAnswer::getAttemptId, attemptId));
    return answers.stream()
        .filter(a -> a.getScoreGained() != null)
        .filter(a -> {
          ExamQuestion question = a.getQuestionId() == null
              ? null : examQuestions.get(a.getQuestionId());
          return question != null && Integer.valueOf(4).equals(question.getType());
        })
        .map(AttemptAnswer::getScoreGained)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  /**
   * 主观题必须全部评完才能把答卷标成"已评分"：只要漏一题，这题就永久记 0 分，
   * 而答卷状态已是已评分，管理员再也进不去补评（待评卷列表只列 status=2）。
   */
  private void assertAllSubjectiveGraded(Long attemptId, Map<Long, ExamQuestion> examQuestions) {
    List<ExamQuestion> subjectiveQuestions = examQuestions.values().stream()
        .filter(q -> Integer.valueOf(4).equals(q.getType()))
        .toList();
    if (subjectiveQuestions.isEmpty()) {
      return;
    }
    Set<Long> scoredQuestionIds = answerMapper.selectList(
            Wrappers.<AttemptAnswer>lambdaQuery().eq(AttemptAnswer::getAttemptId, attemptId))
        .stream()
        .filter(a -> a.getQuestionId() != null && a.getScoreGained() != null)
        .map(AttemptAnswer::getQuestionId)
        .collect(Collectors.toSet());
    List<String> missing = subjectiveQuestions.stream()
        .filter(q -> !scoredQuestionIds.contains(q.getId()))
        .map(q -> q.getQuestionNo() == null ? "未知题号" : "第 " + q.getQuestionNo() + " 题")
        .toList();
    if (!missing.isEmpty()) {
      String names = missing.stream().limit(5).collect(Collectors.joining("、"))
          + (missing.size() > 5 ? " 等" : "");
      throw new BizException("还有 " + missing.size() + " 道主观题未评分（" + names
          + "），请全部评完再提交，否则答卷会一直停留在待评分状态");
    }
  }


  private int remainingSeconds(ExamAttempt attempt, Exam exam, ExamAssignment assignment) {
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime startedAt = attempt.getStartedAt() == null ? now : attempt.getStartedAt();
    int durationMinutes = exam.getDurationMinutes() == null
        ? 60 : Math.max(1, exam.getDurationMinutes());
    LocalDateTime expiresAt = startedAt.plusSeconds(durationMinutes * 60L);
    if (assignment != null && assignment.getDeadlineAt() != null
        && assignment.getDeadlineAt().isBefore(expiresAt)) {
      expiresAt = assignment.getDeadlineAt();
    }
    if (exam.getEndAt() != null && exam.getEndAt().isBefore(expiresAt)) {
      expiresAt = exam.getEndAt();
    }
    long seconds = Duration.between(now, expiresAt).getSeconds();
    return (int) Math.max(0, Math.min(Integer.MAX_VALUE, seconds));
  }

  private ExamAttempt requireOwnAttempt(Long attemptId, Long userId) {
    ExamAttempt attempt = attemptMapper.selectById(attemptId);
    if (attempt == null) {
      throw BizException.notFound("答卷不存在");
    }
    if (!userId.equals(attempt.getUserId())) {
      throw BizException.forbidden("无权操作该答卷");
    }
    return attempt;
  }

  /** 新会话 ID：32 位十六进制，够长到不可猜，也不占索引空间。 */
  private String newAttemptSession() {
    return UUID.randomUUID().toString().replace("-", "");
  }

  /**
   * 进入考场就换一把"写答案的钥匙"：开考、断点续考、刷新页面都会走到这里。
   * 换新之后，之前那个窗口手里的旧 ID 立刻失效——它的下一次保存会被 409 挡下，
   * 而不是悄悄把新窗口刚改好的答案覆盖回旧值。
   */
  private String rotateAttemptSession(ExamAttempt attempt) {
    String sessionId = newAttemptSession();
    ExamAttempt update = new ExamAttempt();
    update.setId(attempt.getId());
    update.setSessionId(sessionId);
    attemptMapper.updateById(update);
    attempt.setSessionId(sessionId);
    return sessionId;
  }

  /**
   * 写答案必须持有当前会话 ID。
   * 早期创建的答卷（session_id 为空）不拦，避免升级后正在进行的考试突然写不进去。
   */
  private void assertAttemptSession(ExamAttempt attempt, String sessionId) {
    String current = attempt.getSessionId();
    if (current == null || current.isBlank()) {
      return;
    }
    if (!current.equals(sessionId)) {
      throw new BizException(409,
          "这份答卷已在其他窗口打开，这里的修改不会被保存；请关闭其他窗口后点『重新进入考场』继续");
    }
  }

  private Exam requireExam(Long id) {
    Exam exam = examMapper.selectById(id);
    if (exam == null) {
      throw BizException.notFound("考试不存在");
    }
    return exam;
  }

  private boolean isExamSaveRequest(ExamSaveRequest request) {
    return request.title() != null || request.organizer() != null
        || request.startAt() != null || request.endAt() != null
        || request.durationMinutes() != null;
  }

  private void validateSave(ExamSaveRequest request, Long excludeId) {
    if (request.title() == null || request.title().isBlank()) {
      throw new BizException("考试标题不能为空");
    }
    if (request.organizer() == null || request.organizer().isBlank()) {
      throw new BizException("组织方不能为空");
    }
    if (request.startAt() == null) {
      throw new BizException("请选择考试开始时间");
    }
    if (request.endAt() == null) {
      throw new BizException("请选择考试结束时间");
    }
    if (!request.endAt().isAfter(request.startAt())) {
      throw new BizException("结束时间需要晚于开始时间");
    }
    if (request.durationMinutes() == null || request.durationMinutes() <= 0) {
      throw new BizException("考试时长必须大于 0 分钟");
    }
    if (request.totalScore() != null
        && (request.totalScore().compareTo(BigDecimal.ZERO) <= 0
            || request.totalScore().compareTo(BigDecimal.valueOf(100)) > 0)) {
      // 草稿卷可以先不足 100 分（发布时才强制），但不可能超过 100 或为 0。
      throw new BizException("试卷总分需在 0 到 100 分之间，最终发布时必须恰好 100 分");
    }
    if (request.passScore() != null && request.passScore().compareTo(PASS_SCORE_FIXED) != 0) {
      throw new BizException("及格分固定为 60 分，不支持自定义");
    }
    if (request.code() != null && !request.code().isBlank()) {
      var query = Wrappers.<Exam>lambdaQuery().eq(Exam::getCode, request.code().trim());
      if (excludeId != null) {
        query.ne(Exam::getId, excludeId);
      }
      if (examMapper.selectCount(query) > 0) {
        throw new BizException(409, "考试编号已存在");
      }
    }
  }

  private String generateExamCode() {
    String prefix = "EXAM-" + Year.now().getValue() + "-";
    long sequence = examMapper.countCodesIncludingDeleted(prefix) + 1;
    String code;
    do {
      code = prefix + String.format("%03d", sequence++);
    } while (examMapper.countCodesIncludingDeleted(code) > 0);
    return code;
  }

  private void apply(Exam exam, ExamSaveRequest request) {
    if (request.code() != null) exam.setCode(request.code().trim());
    if (request.title() != null) exam.setTitle(request.title());
    if (request.organizer() != null) exam.setOrganizer(request.organizer());
    if (request.startAt() != null) exam.setStartAt(request.startAt());
    if (request.endAt() != null) exam.setEndAt(request.endAt());
  }

  private Map<String, Object> toExamItem(Exam exam) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", exam.getId());
    item.put("code", exam.getCode());
    item.put("title", exam.getTitle());
    item.put("organizer", exam.getOrganizer());
    item.put("statusCode", exam.getStatus());
    item.put("status", statusText(exam.getStatus()));
    item.put("startAt", exam.getStartAt());
    item.put("endAt", exam.getEndAt());
    item.put("timeWindow", timeWindow(exam.getStartAt(), exam.getEndAt()));
    item.put("durationMinutes", exam.getDurationMinutes());
    item.put("totalScore", exam.getTotalScore());
    item.put("passScore", exam.getPassScore());
    item.put("createdBy", exam.getCreatedBy());
    item.put("createdAt", exam.getCreatedAt());
    item.put("updatedAt", exam.getUpdatedAt());
    return item;
  }

  private String timeWindow(Object start, Object end) {
    if (start == null && end == null) {
      return null;
    }
    String s = start == null ? "" : start.toString().replace('T', ' ');
    String e = end == null ? "" : end.toString().replace('T', ' ');
    return (s + (e.isBlank() ? "" : " ~ " + e)).trim();
  }

  private String normalizeKeys(String value) {
    if (value == null) {
      return "";
    }
    return value.replaceAll("[^A-Za-z0-9]", "").toUpperCase().chars()
        .sorted()
        .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
        .toString();
  }

  private String statusText(Object rawStatus) {
    Integer status = Numbers.toInteger(rawStatus);
    if (status == null) {
      return "草稿";
    }
    return switch (status) {
      case 2 -> "未开始";
      case 3 -> "进行中";
      case 4 -> "已结束";
      default -> "草稿";
    };
  }

  private String assignmentStatusText(Object rawStatus) {
    Integer status = Numbers.toInteger(rawStatus);
    if (status == null) {
      return "";
    }
    return switch (status) {
      case 2 -> "已完成";
      case 3 -> "已逾期";
      default -> "待参加";
    };
  }

  private String attemptStatusText(Object rawStatus) {
    Integer status = Numbers.toInteger(rawStatus);
    if (status == null) {
      return "";
    }
    return switch (status) {
      case 1 -> "作答中";
      case 2 -> "待评分";
      case 3 -> "已评分";
      case 4 -> "系统强制交卷";
      default -> "未知";
    };
  }

  public record ExamSaveRequest(String code, String title, String organizer,
      Integer status, LocalDateTime startAt, LocalDateTime endAt,
      Integer durationMinutes, BigDecimal totalScore, BigDecimal passScore,
      List<Long> questionIds) {
  }

  public record AssignRequest(List<Long> userIds, Integer attemptsAllowed,
      LocalDateTime deadlineAt) {
  }

  public record GradeRequest(BigDecimal subjectiveScore, List<AnswerGrade> answers) {
  }

  public record AnswerGrade(Long answerId, Long questionId, BigDecimal scoreGained) {
  }

  public record AnswerSaveRequest(@NotNull(message = "缺少题目ID") Long questionId,
      String selectedKeys, String answerText, Boolean flagged, Integer remainingSeconds,
      // 这个窗口进入考场时拿到的会话 ID，用来确认自己是当前唯一在作答的窗口
      String examSessionId) {
  }

  /** 自动抽题请求：按题型数量从公共题库随机抽题，空/0 表示该题型不抽。 */
  public record AutoAssembleRequest(Integer singleCount, Integer multipleCount,
      Integer judgeCount, Integer essayCount, Integer targetScore) {
  }
}
