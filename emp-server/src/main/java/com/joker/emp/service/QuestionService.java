package com.joker.emp.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joker.emp.common.BizException;
import com.joker.emp.entity.Exam;
import com.joker.emp.entity.ExamAttempt;
import com.joker.emp.entity.ExamQuestion;
import com.joker.emp.entity.QuestionOption;
import com.joker.emp.mapper.ExamAttemptMapper;
import com.joker.emp.mapper.ExamMapper;
import com.joker.emp.mapper.ExamQuestionMapper;
import com.joker.emp.mapper.QuestionOptionMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuestionService {

  private final ExamQuestionMapper questionMapper;
  private final QuestionOptionMapper optionMapper;
  private final ExamMapper examMapper;
  private final ExamAttemptMapper attemptMapper;
  private final OperationLogService logService;

  public QuestionService(ExamQuestionMapper questionMapper, QuestionOptionMapper optionMapper,
      ExamMapper examMapper, ExamAttemptMapper attemptMapper, OperationLogService logService) {
    this.questionMapper = questionMapper;
    this.optionMapper = optionMapper;
    this.examMapper = examMapper;
    this.attemptMapper = attemptMapper;
    this.logService = logService;
  }

  /** 不分页版本：组卷、试卷详情等需要全量题目的场景继续使用。 */
  public List<Map<String, Object>> list(Long examId, Integer type, String keyword,
      boolean standalone) {
    return listPage(examId, type, keyword, standalone, null, null).records();
  }

  /**
   * 分页查询题库。page/size 为空时返回全部（兼容旧调用）。
   * 返回 total/page/size/records，前端据此做服务端分页。
   */
  public PageResult listPage(Long examId, Integer type, String keyword, boolean standalone,
      Integer page, Integer size) {
    String keywordFilter = keyword == null ? null : keyword.trim();
    var wrapper = Wrappers.<ExamQuestion>lambdaQuery()
        // 备用题库用 IS NULL 判断（eq(..., null) 会生成 = NULL，永远匹配不到）
        .isNull(standalone, ExamQuestion::getExamId)
        .eq(!standalone && examId != null, ExamQuestion::getExamId, examId)
        .eq(type != null, ExamQuestion::getType, type)
        .and(keywordFilter != null && !keywordFilter.isBlank(), w -> w
            .like(ExamQuestion::getTitle, keywordFilter))
        .orderByAsc(ExamQuestion::getQuestionNo)
        .orderByAsc(ExamQuestion::getId);

    boolean paged = page != null && size != null && page > 0 && size > 0;
    List<ExamQuestion> questions;
    long total;
    if (paged) {
      var mp = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<ExamQuestion>(
          page, size);
      var result = questionMapper.selectPage(mp, wrapper);
      questions = result.getRecords();
      total = result.getTotal();
    } else {
      questions = questionMapper.selectList(wrapper);
      total = questions.size();
    }
    Map<Long, List<QuestionOption>> options = optionsOf(
        questions.stream().map(ExamQuestion::getId).toList());
    Map<Long, Long> referenceCounts = referenceCountsOf(
        questions.stream().map(ExamQuestion::getId).toList());
    List<Map<String, Object>> records = questions.stream()
        .map(q -> {
          Map<String, Object> item = new LinkedHashMap<>(
              toItem(q, options.getOrDefault(q.getId(), List.of()), true));
          // 题库题会带上“被 N 张卷面引用”，卷面题则指向自己的来源题
          item.put("referenceCount", referenceCounts.getOrDefault(q.getId(), 0L));
          return item;
        })
        .toList();
    return new PageResult(total, paged ? page : 1, paged ? size : (int) total, records);
  }

  public record PageResult(long total, int page, int size, List<Map<String, Object>> records) {
  }

  /** 各题型数量统计；standalone=true 只统计未关联考试的题，examId 可限定某张试卷。 */
  public Map<String, Object> typeStats(Long examId, boolean standalone) {
    var wrapper = Wrappers.<ExamQuestion>lambdaQuery()
        .isNull(standalone, ExamQuestion::getExamId)
        .eq(!standalone && examId != null, ExamQuestion::getExamId, examId)
        .select(ExamQuestion::getType);
    Map<Integer, Long> counts = new java.util.LinkedHashMap<>();
    for (ExamQuestion q : questionMapper.selectList(wrapper)) {
      counts.merge(q.getType(), 1L, Long::sum);
    }
    Map<String, Object> result = new java.util.LinkedHashMap<>();
    result.put("total", counts.values().stream().mapToLong(Long::longValue).sum());
    result.put("single", counts.getOrDefault(1, 0L));
    result.put("multiple", counts.getOrDefault(2, 0L));
    result.put("judgment", counts.getOrDefault(3, 0L));
    result.put("application", counts.getOrDefault(4, 0L));
    return result;
  }

  public Map<String, Object> detail(Long id) {
    ExamQuestion question = requireQuestion(id);
    Map<String, Object> item = new LinkedHashMap<>(
        toItem(question, optionsOf(List.of(id)).getOrDefault(id, List.of()), true));
    item.put("sourceId", question.getSourceId());
    List<Map<String, Object>> refs = references(id);
    item.put("referenceCount", refs.size());
    item.put("references", refs);
    return item;
  }

  /** 轻量校验题目是否属于指定考试，避免每次保存答案都加载整套题目与选项。 */
  public boolean existsInExam(Long examId, Long questionId) {
    if (examId == null || questionId == null) {
      return false;
    }
    Long count = questionMapper.selectCount(Wrappers.<ExamQuestion>lambdaQuery()
        .eq(ExamQuestion::getId, questionId)
        .eq(ExamQuestion::getExamId, examId));
    return count != null && count > 0;
  }

  @Transactional
  public Map<String, Object> create(QuestionSaveRequest request) {
    validate(request);
    if (request.examId() != null && request.examId() > 0) {
      assertExamEditable(request.examId());
    }
    ExamQuestion question = new ExamQuestion();
    apply(question, request);
    if (question.getQuestionNo() == null || question.getQuestionNo() == 0) {
      question.setQuestionNo(nextQuestionNo(question.getExamId()));
    }
    questionMapper.insert(question);
    saveOptions(question.getId(), request.options());
    refreshExamSnapshot(question.getExamId());
    logService.record("exam", "新增题目：" + truncate(question.getTitle()), "question", question.getId());
    return detail(question.getId());
  }

  @Transactional
  public Map<String, Object> update(Long id, QuestionSaveRequest request) {
    ExamQuestion question = requireQuestion(id);
    Long previousExamId = question.getExamId();
    Long requestedExamId = request.examId() == null ? previousExamId
        : (request.examId() == 0 ? null : request.examId());
    boolean examChanged = !Objects.equals(previousExamId, requestedExamId);
    // 已发布或已有作答的试卷：题干、选项、答案、分值与换卷全部锁定，
    // 避免考试进行中被改动（来源考试已删除时仍允许回收编辑）。
    assertSourceExamEditable(previousExamId);
    if (examChanged && requestedExamId != null) {
      assertExamEditable(requestedExamId);
    }
    apply(question, request);
    questionMapper.updateById(question);
    if (request.options() != null) {
      saveOptions(id, request.options());
    }
    if (examChanged) {
      refreshExamSnapshot(previousExamId);
    }
    refreshExamSnapshot(question.getExamId());
    logService.record("exam", "更新题目：" + truncate(question.getTitle()), "question", id);
    return detail(id);
  }

  @Transactional
  public void remove(Long id) {
    ExamQuestion question = requireQuestion(id);
    Long examId = question.getExamId();
    assertSourceExamEditable(examId);
    optionMapper.delete(Wrappers.<QuestionOption>lambdaQuery()
        .eq(QuestionOption::getQuestionId, id));
    questionMapper.deleteById(id);
    refreshExamSnapshot(examId);
    logService.record("exam", "删除题目：" + truncate(question.getTitle()), "question", id);
  }

  @Transactional
  public void replaceExamQuestions(Long examId, List<Long> questionIds) {
    assertExamEditable(examId);
    List<Long> selectedIds = new ArrayList<>(new LinkedHashSet<>(questionIds));
    if (selectedIds.contains(null)) {
      throw new BizException("题目列表包含无效题目");
    }

    List<ExamQuestion> selected = selectedIds.isEmpty()
        ? List.of() : questionMapper.selectBatchIds(selectedIds);
    if (selected.size() != selectedIds.size()) {
      throw new BizException("部分题目不存在，请刷新题库后重试");
    }
    Map<Long, ExamQuestion> selectedById = selected.stream()
        .collect(Collectors.toMap(ExamQuestion::getId, Function.identity()));
    BigDecimal selectedTotalScore = selected.stream()
        .map(question -> question.getScore() == null ? BigDecimal.ZERO : question.getScore())
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    if (selectedTotalScore.compareTo(BigDecimal.valueOf(100)) != 0) {
      throw new BizException("试卷总分必须恰好为 100 分，当前为 "
          + selectedTotalScore.stripTrailingZeros().toPlainString() + " 分");
    }

    List<ExamQuestion> current = questionsOf(examId);
    Set<Long> retainedIds = new LinkedHashSet<>();
    int questionNo = 1;
    for (Long selectedId : selectedIds) {
      ExamQuestion source = selectedById.get(selectedId);
      if (Objects.equals(source.getExamId(), examId)) {
        source.setQuestionNo(questionNo++);
        questionMapper.updateById(source);
        retainedIds.add(source.getId());
      } else {
        ExamQuestion copy = new ExamQuestion();
        copy.setExamId(examId);
        // 记录来源：来自题库原题时记原题 id；若选中的是别的卷的副本，则把来源顺延到原题，
        // 避免出现“副本的副本”这种断链。
        copy.setSourceId(source.getSourceId() != null ? source.getSourceId() : source.getId());
        copy.setQuestionNo(questionNo++);
        copy.setType(source.getType());
        copy.setScore(source.getScore());
        copy.setTitle(source.getTitle());
        copy.setCorrectAnswer(source.getCorrectAnswer());
        copy.setReferenceAnswer(source.getReferenceAnswer());
        copy.setAnalysis(source.getAnalysis());
        questionMapper.insert(copy);
        List<QuestionOption> options = optionsOf(List.of(source.getId()))
            .getOrDefault(source.getId(), List.of());
        saveOptions(copy.getId(), options.stream().map(option -> new OptionSaveRequest(
            option.getOptionKey(), option.getContent(), option.getExplanation(),
            option.getSortNo())).toList());
      }
    }

    for (ExamQuestion oldQuestion : current) {
      if (!retainedIds.contains(oldQuestion.getId())) {
        optionMapper.delete(Wrappers.<QuestionOption>lambdaQuery()
            .eq(QuestionOption::getQuestionId, oldQuestion.getId()));
        questionMapper.deleteById(oldQuestion.getId());
      }
    }
    // 组卷完成后回写考试满分，避免 exam.total_score 与题目分值合计不一致
    refreshExamSnapshot(examId);
  }

  private void assertExamEditable(Long examId) {
    Exam exam = examMapper.selectById(examId);
    if (exam == null) {
      throw BizException.notFound("所属考试不存在");
    }
    long attemptCount = attemptMapper.selectCount(Wrappers.<ExamAttempt>lambdaQuery()
        .eq(ExamAttempt::getExamId, examId));
    if (!Objects.equals(exam.getStatus(), 1) || attemptCount > 0) {
      throw new BizException("考试已发布或已有作答记录，试卷题目已锁定");
    }
  }

  /**
   * 题目“来源考试”的校验：考试已被删除时题目视为公共题库题，允许编辑、删除和换卷；
   * 考试仍在时按原有规则锁定（已发布或已有作答则不可改）。
   */
  private void assertSourceExamEditable(Long examId) {
    if (examId == null) {
      return;
    }
    if (examMapper.selectById(examId) == null) {
      return;
    }
    assertExamEditable(examId);
  }

  /**
   * 删除考试时回收该卷题目：题库里已有同一道题的副本直接清掉，其余退回公共题库
   * （exam_id 置空），避免出现既看不见也维护不了的“孤儿题目”。
   */
  @Transactional
  public int detachFromExam(Long examId) {
    if (examId == null) {
      return 0;
    }
    List<ExamQuestion> questions = questionsOf(examId);
    if (questions.isEmpty()) {
      return 0;
    }
    List<ExamQuestion> publicQuestions = questionMapper.selectList(
        Wrappers.<ExamQuestion>lambdaQuery().isNull(ExamQuestion::getExamId));
    Map<Long, List<QuestionOption>> publicOptions = optionsOf(publicQuestions.stream()
        .map(ExamQuestion::getId).toList());
    // 优先按 source_id 判定“题库里已有原题”，指纹只用于没有来源信息的历史数据。
    Set<Long> publicIds = publicQuestions.stream().map(ExamQuestion::getId)
        .collect(Collectors.toSet());
    Set<String> publicFingerprints = publicQuestions.stream()
        .map(item -> fingerprint(item, publicOptions.getOrDefault(item.getId(), List.of())))
        .collect(Collectors.toSet());
    Map<Long, List<QuestionOption>> currentOptions = optionsOf(questions.stream()
        .map(ExamQuestion::getId).toList());
    int recycled = 0;
    for (ExamQuestion question : questions) {
      boolean duplicated = question.getSourceId() != null
          ? publicIds.contains(question.getSourceId())
          : publicFingerprints.contains(
              fingerprint(question, currentOptions.getOrDefault(question.getId(), List.of())));
      if (duplicated) {
        optionMapper.delete(Wrappers.<QuestionOption>lambdaQuery()
            .eq(QuestionOption::getQuestionId, question.getId()));
        questionMapper.deleteById(question.getId());
        continue;
      }
      // 退回题库的题目自己就是原题，来源标记一并清空
      questionMapper.update(null, Wrappers.<ExamQuestion>lambdaUpdate()
          .eq(ExamQuestion::getId, question.getId())
          .set(ExamQuestion::getExamId, null)
          .set(ExamQuestion::getSourceId, null));
      recycled++;
    }
    return recycled;
  }

  /** 批量统计题库题目被多少张卷面引用（按 source_id 聚合），用于题库列表的“引用”列。 */
  private Map<Long, Long> referenceCountsOf(List<Long> libraryIds) {
    if (libraryIds == null || libraryIds.isEmpty()) {
      return Map.of();
    }
    return questionMapper.selectList(Wrappers.<ExamQuestion>lambdaQuery()
            .in(ExamQuestion::getSourceId, libraryIds)
            .select(ExamQuestion::getSourceId))
        .stream()
        .map(ExamQuestion::getSourceId)
        .filter(Objects::nonNull)
        .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
  }

  /** 某道题被哪些卷面引用：卷名、状态、题号、是否还能同步。 */
  public List<Map<String, Object>> references(Long questionId) {
    if (questionId == null) {
      return List.of();
    }
    List<ExamQuestion> copies = questionMapper.selectList(Wrappers.<ExamQuestion>lambdaQuery()
        .eq(ExamQuestion::getSourceId, questionId)
        .orderByAsc(ExamQuestion::getExamId)
        .orderByAsc(ExamQuestion::getQuestionNo));
    if (copies.isEmpty()) {
      return List.of();
    }
    Set<Long> examIds = copies.stream().map(ExamQuestion::getExamId).filter(Objects::nonNull)
        .collect(Collectors.toCollection(LinkedHashSet::new));
    Map<Long, Exam> exams = examIds.isEmpty() ? Map.of()
        : examMapper.selectBatchIds(examIds).stream()
            .collect(Collectors.toMap(Exam::getId, Function.identity()));
    Map<Long, Long> attempts = attemptCountsOf(examIds);
    List<Map<String, Object>> rows = new ArrayList<>();
    for (ExamQuestion copy : copies) {
      Exam exam = exams.get(copy.getExamId());
      long attemptCount = attempts.getOrDefault(copy.getExamId(), 0L);
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("copyId", copy.getId());
      row.put("examId", copy.getExamId());
      row.put("examTitle", exam == null ? null : exam.getTitle());
      row.put("examStatus", exam == null ? null : exam.getStatus());
      row.put("examStatusLabel", exam == null ? "考试已删除" : examStatusLabel(exam.getStatus()));
      row.put("questionNo", copy.getQuestionNo());
      row.put("score", copy.getScore());
      row.put("attemptCount", attemptCount);
      row.put("syncable", isSyncable(exam, attemptCount));
      rows.add(row);
    }
    return rows;
  }

  /**
   * 把题库题目的内容推送到引用它的卷面副本（题干、选项、答案、解析）。
   * 分值与题号属于卷面自身编排，不覆盖；已发布或已有作答的卷面跳过并说明原因。
   */
  @Transactional
  public Map<String, Object> syncToReferences(Long questionId) {
    ExamQuestion source = requireQuestion(questionId);
    if (source.getExamId() != null) {
      throw new BizException("只能把题库里的题目同步到卷面，卷面题请直接编辑所属考试");
    }
    List<QuestionOption> sourceOptions = optionsOf(List.of(questionId))
        .getOrDefault(questionId, List.of());
    List<ExamQuestion> copies = questionMapper.selectList(Wrappers.<ExamQuestion>lambdaQuery()
        .eq(ExamQuestion::getSourceId, questionId));
    int updated = 0;
    Set<Long> touchedExams = new LinkedHashSet<>();
    List<Map<String, Object>> skipped = new ArrayList<>();
    for (ExamQuestion copy : copies) {
      Exam exam = copy.getExamId() == null ? null : examMapper.selectById(copy.getExamId());
      long attemptCount = copy.getExamId() == null ? 0L
          : attemptMapper.selectCount(Wrappers.<ExamAttempt>lambdaQuery()
              .eq(ExamAttempt::getExamId, copy.getExamId()));
      if (exam == null) {
        skipped.add(skipRow(copy, null, "所属考试已删除"));
        continue;
      }
      if (!isSyncable(exam, attemptCount)) {
        skipped.add(skipRow(copy, exam, "考试已发布或已有作答记录，题目已锁定"));
        continue;
      }
      questionMapper.update(null, Wrappers.<ExamQuestion>lambdaUpdate()
          .eq(ExamQuestion::getId, copy.getId())
          .set(ExamQuestion::getType, source.getType())
          .set(ExamQuestion::getTitle, source.getTitle())
          .set(ExamQuestion::getCorrectAnswer, source.getCorrectAnswer())
          .set(ExamQuestion::getReferenceAnswer, source.getReferenceAnswer())
          .set(ExamQuestion::getAnalysis, source.getAnalysis()));
      saveOptions(copy.getId(), sourceOptions.stream().map(option -> new OptionSaveRequest(
          option.getOptionKey(), option.getContent(), option.getExplanation(),
          option.getSortNo())).toList());
      touchedExams.add(copy.getExamId());
      updated++;
    }
    // 分值没动，这里只是保持 exam.total_score 与题目合计一致
    for (Long examId : touchedExams) {
      refreshExamSnapshot(examId);
    }
    if (updated > 0) {
      logService.record("exam",
          "同步题目到 " + updated + " 张卷面：" + truncate(source.getTitle()), "question", questionId);
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("updated", updated);
    result.put("skipped", skipped);
    return result;
  }

  private boolean isSyncable(Exam exam, long attemptCount) {
    return exam != null && Objects.equals(exam.getStatus(), 1) && attemptCount == 0;
  }

  private Map<String, Object> skipRow(ExamQuestion copy, Exam exam, String reason) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("copyId", copy.getId());
    row.put("examId", copy.getExamId());
    row.put("examTitle", exam == null ? null : exam.getTitle());
    row.put("reason", reason);
    return row;
  }

  private Map<Long, Long> attemptCountsOf(Set<Long> examIds) {
    Map<Long, Long> counts = new LinkedHashMap<>();
    for (Long examId : examIds) {
      counts.put(examId, attemptMapper.selectCount(Wrappers.<ExamAttempt>lambdaQuery()
          .eq(ExamAttempt::getExamId, examId)));
    }
    return counts;
  }

  private String examStatusLabel(Integer status) {
    return switch (status == null ? 1 : status) {
      case 2 -> "未开始";
      case 3 -> "进行中";
      case 4 -> "已结束";
      default -> "草稿";
    };
  }

  /** 题目指纹：题型 + 分值 + 题干 + 答案 + 选项内容，用于识别题库里的重复题。 */
  private String fingerprint(ExamQuestion question, List<QuestionOption> options) {
    String optionKey = options.stream()
        .map(option -> option.getOptionKey() + ":" + option.getContent())
        .collect(Collectors.joining("|"));
    BigDecimal score = question.getScore() == null ? BigDecimal.ZERO : question.getScore();
    return question.getType() + "|" + score.stripTrailingZeros().toPlainString() + "|"
        + question.getTitle() + "|" + question.getCorrectAnswer() + "|" + optionKey;
  }

  /** 题目变更后同步试卷缓存字段，保证试卷总分、题量与题库修改保持一致。 */
  private void refreshExamSnapshot(Long examId) {
    if (examId == null) {
      return;
    }
    Exam exam = examMapper.selectById(examId);
    if (exam == null) {
      return;
    }
    List<ExamQuestion> questions = questionsOf(examId);
    BigDecimal totalScore = questions.stream()
        .map(question -> question.getScore() == null ? BigDecimal.ZERO : question.getScore())
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    // 题库侧改题/删题同样必须维持满分 100，避免静默破坏试卷约束
    if (totalScore.compareTo(BigDecimal.valueOf(100)) != 0) {
      throw new BizException("试卷总分必须恰好为 100 分，当前为 "
          + totalScore.stripTrailingZeros().toPlainString() + " 分");
    }
    Exam update = new Exam();
    update.setId(examId);
    update.setTotalScore(totalScore);
    examMapper.updateById(update);
  }

  /** 学员作答视图：不返回正确答案与解析。 */
  public List<Map<String, Object>> learnerQuestions(Long examId) {
    List<ExamQuestion> questions = questionMapper.selectList(Wrappers.<ExamQuestion>lambdaQuery()
        .eq(ExamQuestion::getExamId, examId)
        .orderByAsc(ExamQuestion::getQuestionNo)
        .orderByAsc(ExamQuestion::getId));
    Map<Long, List<QuestionOption>> options = optionsOf(
        questions.stream().map(ExamQuestion::getId).toList());
    return questions.stream()
        .map(q -> toItem(q, options.getOrDefault(q.getId(), List.of()), false))
        .toList();
  }

  public List<ExamQuestion> questionsOf(Long examId) {
    return questionMapper.selectList(Wrappers.<ExamQuestion>lambdaQuery()
        .eq(ExamQuestion::getExamId, examId)
        .orderByAsc(ExamQuestion::getQuestionNo)
        .orderByAsc(ExamQuestion::getId));
  }

  public Map<Long, List<QuestionOption>> optionsOf(List<Long> questionIds) {
    if (questionIds.isEmpty()) {
      return Map.of();
    }
    return optionMapper.selectList(Wrappers.<QuestionOption>lambdaQuery()
            .in(QuestionOption::getQuestionId, questionIds)
            .orderByAsc(QuestionOption::getSortNo)
            .orderByAsc(QuestionOption::getId))
        .stream().collect(Collectors.groupingBy(QuestionOption::getQuestionId));
  }

  public long countByExam(Long examId) {
    return questionMapper.selectCount(Wrappers.<ExamQuestion>lambdaQuery()
        .eq(ExamQuestion::getExamId, examId));
  }

  private void saveOptions(Long questionId, List<OptionSaveRequest> options) {
    optionMapper.delete(Wrappers.<QuestionOption>lambdaQuery()
        .eq(QuestionOption::getQuestionId, questionId));
    if (options == null) {
      return;
    }
    int sort = 0;
    for (OptionSaveRequest option : options) {
      if (option == null || option.key() == null || option.key().isBlank()) {
        continue;
      }
      QuestionOption entity = new QuestionOption();
      entity.setQuestionId(questionId);
      entity.setOptionKey(option.key().trim().toUpperCase());
      entity.setContent(option.content() == null ? "" : option.content());
      entity.setExplanation(option.explanation());
      entity.setSortNo(option.sortNo() == null ? sort : option.sortNo());
      optionMapper.insert(entity);
      sort++;
    }
  }

  private ExamQuestion requireQuestion(Long id) {
    ExamQuestion question = questionMapper.selectById(id);
    if (question == null) {
      throw BizException.notFound("题目不存在");
    }
    return question;
  }

  private void validate(QuestionSaveRequest request) {
    if (request.title() == null || request.title().isBlank()) {
      throw new BizException("题干不能为空");
    }
    if (request.type() == null || request.type() < 1 || request.type() > 4) {
      throw new BizException("题型只能是 1 单选 / 2 多选 / 3 判断 / 4 应用简答");
    }
    if (request.type() <= 3
        && (request.correctAnswer() == null || request.correctAnswer().isBlank())) {
      throw new BizException("客观题必须设置正确答案");
    }
    if (request.type() <= 3 && (request.options() == null || request.options().isEmpty())) {
      throw new BizException("客观题至少需要一个选项");
    }
  }

  private void apply(ExamQuestion question, QuestionSaveRequest request) {
    if (request.examId() != null) {
      question.setExamId(request.examId() == 0 ? null : request.examId());
    }
    if (request.questionNo() != null) question.setQuestionNo(request.questionNo());
    if (request.type() != null) question.setType(request.type());
    if (request.score() != null) question.setScore(request.score());
    if (request.title() != null) question.setTitle(request.title());
    if (request.correctAnswer() != null) {
      question.setCorrectAnswer(request.correctAnswer().isBlank()
          ? null : request.correctAnswer().trim().toUpperCase());
    }
    if (request.referenceAnswer() != null) question.setReferenceAnswer(request.referenceAnswer());
    if (request.analysis() != null) question.setAnalysis(request.analysis());
    if (question.getScore() == null) question.setScore(defaultScore(question.getType()));
    if (question.getQuestionNo() == null) question.setQuestionNo(0);
  }

  /**
   * 分值规则：单选 2 分 / 多选 4 分 / 判断 2 分 / 应用题 8 分。
   * 管理端与批量导入未显式给分时按此兜底，保证新建题目与题库口径一致。
   */
  private BigDecimal defaultScore(Integer type) {
    return switch (type == null ? 1 : type) {
      case 2 -> BigDecimal.valueOf(4);
      case 4 -> BigDecimal.valueOf(8);
      default -> BigDecimal.valueOf(2);
    };
  }

  private int nextQuestionNo(Long examId) {
    if (examId == null) {
      return 0;
    }
    List<ExamQuestion> questions = questionsOf(examId);
    return questions.stream().map(ExamQuestion::getQuestionNo)
        .filter(java.util.Objects::nonNull).max(Integer::compareTo).orElse(0) + 1;
  }

  private Map<String, Object> toItem(ExamQuestion question, List<QuestionOption> options,
      boolean includeAnswer) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("id", question.getId());
    item.put("examId", question.getExamId());
    item.put("sourceId", question.getSourceId());
    item.put("questionNo", question.getQuestionNo());
    item.put("type", typeCode(question.getType()));
    item.put("typeCode", question.getType());
    item.put("typeLabel", typeLabel(question.getType()));
    item.put("score", question.getScore());
    item.put("title", question.getTitle());
    List<Map<String, Object>> optionItems = new ArrayList<>();
    for (QuestionOption option : options) {
      Map<String, Object> oi = new LinkedHashMap<>();
      oi.put("id", option.getId());
      oi.put("key", option.getOptionKey());
      oi.put("text", option.getContent());
      oi.put("content", option.getContent());
      if (includeAnswer) {
        oi.put("explanation", option.getExplanation());
      }
      optionItems.add(oi);
    }
    item.put("options", optionItems);
    if (includeAnswer) {
      item.put("answer", question.getCorrectAnswer());
      item.put("correctAnswer", question.getCorrectAnswer());
      item.put("referenceAnswer", question.getReferenceAnswer());
      item.put("analysis", question.getAnalysis());
    }
    return item;
  }

  private String typeCode(Integer type) {
    return switch (type == null ? 1 : type) {
      case 2 -> "multiple";
      case 3 -> "judgment";
      case 4 -> "application";
      default -> "single";
    };
  }

  private String typeLabel(Integer type) {
    return switch (type == null ? 1 : type) {
      case 2 -> "多选题";
      case 3 -> "判断题";
      case 4 -> "应用/简答";
      default -> "单选题";
    };
  }

  private String truncate(String title) {
    if (title == null) {
      return "";
    }
    return title.length() <= 40 ? title : title.substring(0, 40) + "…";
  }

  public record QuestionSaveRequest(Long examId, Integer questionNo, Integer type,
      BigDecimal score, String title, String correctAnswer, String referenceAnswer,
      String analysis, List<OptionSaveRequest> options) {
  }

  public record OptionSaveRequest(String key, String content, String explanation,
      Integer sortNo) {
  }
}
