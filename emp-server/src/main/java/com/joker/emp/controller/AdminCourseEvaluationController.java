package com.joker.emp.controller;

import com.joker.emp.common.ApiResponse;
import com.joker.emp.common.PageResult;
import com.joker.emp.security.AdminOnly;
import com.joker.emp.service.CourseEvaluationService;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理端培训评价：统一管理与统计分析。 */
@AdminOnly
@RestController
@RequestMapping("/admin/evaluations")
public class AdminCourseEvaluationController {

  private final CourseEvaluationService evaluationService;

  public AdminCourseEvaluationController(CourseEvaluationService evaluationService) {
    this.evaluationService = evaluationService;
  }

  @GetMapping
  public ApiResponse<PageResult<Map<String, Object>>> page(
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) Long courseId,
      @RequestParam(required = false) Integer rating) {
    return ApiResponse.ok(evaluationService.page(page, size, keyword, courseId, rating));
  }

  @GetMapping("/overview")
  public ApiResponse<Map<String, Object>> overview() {
    return ApiResponse.ok(evaluationService.overview());
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> remove(@PathVariable Long id) {
    evaluationService.remove(id);
    return ApiResponse.ok();
  }
}