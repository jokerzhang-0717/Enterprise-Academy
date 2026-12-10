package com.joker.emp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

// 学员对课程的评价，同一学员同一课程只有一条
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