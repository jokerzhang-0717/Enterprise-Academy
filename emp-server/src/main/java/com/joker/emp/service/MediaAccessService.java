package com.joker.emp.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joker.emp.common.BizException;
import com.joker.emp.entity.Course;
import com.joker.emp.entity.CourseLesson;
import com.joker.emp.mapper.CourseLessonMapper;
import com.joker.emp.mapper.CourseMapper;
import com.joker.emp.mapper.EnrollmentMapper;
import com.joker.emp.security.AuthContext;
import org.springframework.stereotype.Service;

/** 媒体文件归属校验：课时视频要求课程在架，头像封面登录可读 */
@Service
public class MediaAccessService {

  private final CourseLessonMapper lessonMapper;
  private final CourseMapper courseMapper;

  public MediaAccessService(CourseLessonMapper lessonMapper, CourseMapper courseMapper) {
    this.lessonMapper = lessonMapper;
    this.courseMapper = courseMapper;
  }

/** 校验当前用户能不能读这个对象，不行直接抛异常 */
  public void assertReadable(String objectName) {
    if (objectName == null || objectName.isBlank()) {
      throw BizException.notFound("文件不存在");
    }
    if (AuthContext.require().isAdmin()) {
      return;
    }
    String normalized = objectName.startsWith("/") ? objectName.substring(1) : objectName;
    if (isPublicObject(normalized)) {
      return;
    }
// 先按课时视频反查归属，查不到就当公共资源放行
    CourseLesson lesson = lessonMapper.selectOne(Wrappers.<CourseLesson>lambdaQuery()
        .like(CourseLesson::getVideoUrl, normalized)
        .last("LIMIT 1"));
    if (lesson == null) {
      return;
    }
    Course course = courseMapper.selectById(lesson.getCourseId());
    if (course == null || !Integer.valueOf(2).equals(course.getStatus())) {
// 报名不设门禁，但课程下架或删了，旧链接也不能再取到视频
      throw BizException.notFound("课程不存在或已下架");
    }
  }

/** 头像、封面这类公共资源，登录就能读 */
  private boolean isPublicObject(String objectName) {
    String lower = objectName.toLowerCase();
    if (lower.startsWith("avatar/") || lower.contains("/avatar/")) {
      return true;
    }
    String fileName = lower.substring(lower.lastIndexOf('/') + 1);
    return fileName.startsWith("cover") || lower.contains("/cover/");
  }
}