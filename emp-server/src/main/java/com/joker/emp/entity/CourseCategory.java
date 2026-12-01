package com.joker.emp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * course_category
 */
@Data
@TableName("course_category")
public class CourseCategory {

  @TableId(type = IdType.AUTO)
  private Long id;

  /** 业务编码，由分类中文名自动生成拼音（如 大模型 → damoxing），拼音为空时退回 cat-N */
  private String code;

  /** 分类中文名，如 Java 开发 / 大模型 */
  private String label;

  private Integer sortNo;
}
