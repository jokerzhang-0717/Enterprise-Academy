package com.joker.emp.service;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 超时答卷兜底：每分钟扫一次「已过交卷时间但仍停在作答中」的答卷，按考生已保存的答案自动交卷。
 *
 * <p>为什么需要这一步：考生直接关浏览器、不点「提交试卷」时，答卷会一直停在「作答中」。
 * 该场考试的允许次数在开考时已经算过，他重开不了；管理员那边又只能看到一条永远处理不掉的
 * 进行中记录。没有这个任务，这类答卷只能靠人工去数据库里改。
 *
 * <p>判分逻辑完全复用 {@link ExamService#autoSubmit(Long)}（与手动交卷同一套），
 * 所以自动交卷的成绩、客观题得分、待评状态与手动交卷完全一致；只有落库条件使用
 * {@code status=1} 做幂等，重复扫描不会重复计次。
 */
@Slf4j
@Component
public class ExamAutoSubmitJob {

  private static final int BATCH_LIMIT = 200;

  private final ExamService examService;

  public ExamAutoSubmitJob(ExamService examService) {
    this.examService = examService;
  }

  @Scheduled(
      fixedDelayString = "${emp.exam.auto-submit-interval-ms:60000}",
      initialDelayString = "${emp.exam.auto-submit-initial-delay-ms:30000}")
  public void sweep() {
    List<Long> expired;
    try {
      expired = examService.expiredAttemptIds(BATCH_LIMIT);
    } catch (RuntimeException ex) {
      // 数据库抖动之类的临时故障：这一轮跳过，下一轮再来，不要把异常抛给调度线程
      log.warn("扫描超时答卷失败，本轮跳过: {}", ex.getMessage());
      return;
    }
    if (expired.isEmpty()) {
      return;
    }
    int done = 0;
    for (Long attemptId : expired) {
      try {
        if (examService.autoSubmit(attemptId)) {
          done++;
        }
      } catch (RuntimeException ex) {
        // 单条失败不影响其它答卷：记下来继续下一条
        log.warn("答卷 #{} 自动交卷失败: {}", attemptId, ex.getMessage());
      }
    }
    log.info("超时答卷自动交卷：扫描到 {} 份，成功 {} 份", expired.size(), done);
  }
}