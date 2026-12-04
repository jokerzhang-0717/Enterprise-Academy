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

/**
 * 媒体文件归属校验。
 *
 * <p>`/files/view/**` 之前只校验"已登录"，任何登录用户拿到对象名就能下载任意课程视频，
 * 包括草稿、下架、已删除课程的视频。课程在本系统里对全体登录用户开放（没有"报名"
 * 这一道门），所以要守的是"这门课还在架上"：课程课时视频要求课程在架，草稿/下架/软删
 * 一律 404；头像、封面等公共资源对登录用户开放。</p>
 */
@Service
public class MediaAccessService {

  private final CourseLessonMapper lessonMapper;
  private final CourseMapper courseMapper;

  public MediaAccessService(CourseLessonMapper lessonMapper, CourseMapper courseMapper) {
    this.lessonMapper = lessonMapper;
    this.courseMapper = courseMapper;
  }

  /**
   * 校验当前登录用户能否读取该对象；不通过直接抛 BizException。
   *
   * @param objectName MinIO 对象名（已去掉 /files/view/ 前缀并解码）
   */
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
    // 先按课时视频反查归属；查不到说明不是课程视频（证书、公告附件、历史文件等），按原逻辑放行。
    CourseLesson lesson = lessonMapper.selectOne(Wrappers.<CourseLesson>lambdaQuery()
        .like(CourseLesson::getVideoUrl, normalized)
        .last("LIMIT 1"));
    if (lesson == null) {
      return;
    }
    Course course = courseMapper.selectById(lesson.getCourseId());
    if (course == null || !Integer.valueOf(2).equals(course.getStatus())) {
      // 报名不是这个系统里的门禁：在架课程的视频对全体登录用户开放。
      // 这里守的是"课程下架/删除之后，旧链接也取不到视频"。
      throw BizException.notFound("课程不存在或已下架");
    }
  }

  /**
   * 头像、课程封面等目录内的公共资源：登录即可读（课程列表、个人中心都会直接引用）。
   *
   * <p>按「路径段 / 文件名」判定而不是 `contains("cover")`：后者会把
   * `video/import/discover-secret.mp4` 这种对象也当成封面放出去。</p>
   */
  private boolean isPublicObject(String objectName) {
    String lower = objectName.toLowerCase();
    if (lower.startsWith("avatar/") || lower.contains("/avatar/")) {
      return true;
    }
    String fileName = lower.substring(lower.lastIndexOf('/') + 1);
    return fileName.startsWith("cover") || lower.contains("/cover/");
  }
}