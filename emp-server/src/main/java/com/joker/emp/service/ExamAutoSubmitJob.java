package com.joker.emp.service;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 超时答卷兜底：每分钟扫一次，到点自动交卷 */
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
// 临时故障这轮跳过，下轮再来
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
// 单条失败不影响其它答卷
        log.warn("答卷 #{} 自动交卷失败: {}", attemptId, ex.getMessage());
      }
    }
    log.info("超时答卷自动交卷：扫描到 {} 份，成功 {} 份", expired.size(), done);
  }
}