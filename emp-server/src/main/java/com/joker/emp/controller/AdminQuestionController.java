package com.joker.emp.controller;

import com.joker.emp.common.ApiResponse;
import com.joker.emp.security.AdminOnly;
import com.joker.emp.service.QuestionService;
import com.joker.emp.service.QuestionService.QuestionSaveRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@AdminOnly
@RestController
@RequestMapping("/admin/questions")
public class AdminQuestionController {

  private final QuestionService questionService;

  public AdminQuestionController(QuestionService questionService) {
    this.questionService = questionService;
  }

  @GetMapping
  public ApiResponse<Object> list(
      @RequestParam(required = false) Long examId,
      @RequestParam(required = false) Integer type,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "false") boolean standalone,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer size) {
    // 传了 page/size 返回分页对象；不传则保持旧的数组返回，兼容组卷等全量场景
    if (page != null && size != null) {
      return ApiResponse.ok(questionService.listPage(examId, type, keyword, standalone, page, size));
    }
    return ApiResponse.ok(questionService.list(examId, type, keyword, standalone));
  }

  /** 题库统计：各题型数量，供题库页顶部卡片使用（避免前端拉全量题目） */
  @GetMapping("/stats")
  public ApiResponse<Map<String, Object>> stats(
      @RequestParam(required = false) Long examId,
      @RequestParam(defaultValue = "false") boolean standalone) {
    return ApiResponse.ok(questionService.typeStats(examId, standalone));
  }

  @GetMapping("/{id}")
  public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
    return ApiResponse.ok(questionService.detail(id));
  }

  /** 该题被哪些卷面引用（题库页“引用”列的明细） */
  @GetMapping("/{id}/references")
  public ApiResponse<List<Map<String, Object>>> references(@PathVariable Long id) {
    return ApiResponse.ok(questionService.references(id));
  }

  /** 把题库题目的内容同步到未发布且无作答的卷面副本 */
  @PostMapping("/{id}/sync")
  public ApiResponse<Map<String, Object>> sync(@PathVariable Long id) {
    return ApiResponse.ok(questionService.syncToReferences(id));
  }

  @PostMapping
  public ApiResponse<Map<String, Object>> create(@Valid @RequestBody QuestionSaveRequest request) {
    return ApiResponse.ok(questionService.create(request));
  }

  @PutMapping("/{id}")
  public ApiResponse<Map<String, Object>> update(@PathVariable Long id,
      @Valid @RequestBody QuestionSaveRequest request) {
    return ApiResponse.ok(questionService.update(id, request));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> remove(@PathVariable Long id) {
    questionService.remove(id);
    return ApiResponse.ok();
  }
}
