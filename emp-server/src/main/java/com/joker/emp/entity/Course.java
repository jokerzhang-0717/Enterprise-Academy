package com.joker.emp.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * course
 */
@Data
@TableName("course")
public class Course {

  @TableId(type = IdType.AUTO)
  private Long id;

  private String title;

  /** 课程代号，对应 MinIO 存储目录 video/import/<courseCode> */
  private String courseCode;

  private Long categoryId;

  /** 课程卡片上展示的二级标签，如 Java 开发 / Redis / 数据库；学员端分类筛选按此字段聚合 */
  private String subcategoryLabel;

  private Long instructorId;

  private String thumbnailUrl;

  /** 一句话简介 */
  private String summary;

  /** 1 草稿 2 已上架 3 已下架 */
  private Integer status;

  @TableField(fill = FieldFill.INSERT)
  private LocalDateTime createdAt;

  @TableField(fill = FieldFill.INSERT_UPDATE)
  private LocalDateTime updatedAt;

  @TableLogic(value = "null", delval = "now()")
  private LocalDateTime deletedAt;
}
