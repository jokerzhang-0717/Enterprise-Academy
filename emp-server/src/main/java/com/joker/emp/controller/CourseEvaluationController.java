package com.joker.emp.controller;

import com.joker.emp.common.ApiResponse;
import com.joker.emp.service.CourseEvaluationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 学员端培训评价：查看课程评价汇总、提交/修改自己的评价。 */
@RestController
@RequestMapping("/courses/{courseId}/evaluations")
public class CourseEvaluationController {

  private final CourseEvaluationService evaluationService;

  public CourseEvaluationController(CourseEvaluationService evaluationService) {
    this.evaluationService = evaluationService;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> summary(@PathVariable Long courseId) {
    return ApiResponse.ok(evaluationService.courseSummary(courseId));
  }

  @PostMapping
  public ApiResponse<Map<String, Object>> save(@PathVariable Long courseId,
      @Valid @RequestBody EvaluationRequest request) {
    return ApiResponse.ok(
        evaluationService.save(courseId, request.rating(), request.content(),
            request.suggestion()));
  }

  @DeleteMapping
  public ApiResponse<Void> remove(@PathVariable Long courseId) {
    evaluationService.deleteMine(courseId);
    return ApiResponse.ok(null);
  }

  public record EvaluationRequest(
      @NotNull(message = "请选择评分") Integer rating,
      @NotBlank(message = "请填写评价内容")
      @Size(max = 500, message = "评价内容最多 500 个字") String content,
      @Size(max = 500, message = "改进建议最多 500 个字") String suggestion) {
  }
}