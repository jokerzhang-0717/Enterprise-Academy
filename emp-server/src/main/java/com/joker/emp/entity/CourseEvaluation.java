package com.joker.emp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * course_evaluation 培训评价：学员对课程内容与培训效果的评价。
 *
 * <p>同一学员同一课程只保留一条（唯一键 uk_course_evaluation），重复提交按更新处理，
 * 因此这张表不使用逻辑删除，管理端删除即物理删除。
 */
@Data
@TableName("course_evaluation")
public class CourseEvaluation {

  @TableId(type = IdType.AUTO)
  private Long id;

  private Long courseId;

  private Long userId;

  /** 1-5 星 */
  private Integer rating;

  /** 评价内容（课程内容、培训效果的感受） */
  private String content;

  /** 改进建议，可为空 */
  private String suggestion;

  private LocalDateTime createdAt;

  private LocalDateTime updatedAt;
}