package com.joker.emp.security;

/**
 * 媒体会话常量：图片、视频、附件这类无法携带 Authorization 头的请求，
 * 依赖登录/刷新时下发的 HttpOnly Cookie 完成鉴权。
 */
public final class MediaSession {

  /** Cookie 名称；值是以 typ=media 签发的媒体令牌。 */
  public static final String COOKIE_NAME = "emp_media";

  private MediaSession() {
  }
}