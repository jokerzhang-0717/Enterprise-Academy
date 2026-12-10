package com.joker.emp.security;

// 图片视频带不了请求头，靠登录时的 HttpOnly Cookie
public final class MediaSession {

  /** Cookie 名称；值是以 typ=media 签发的媒体令牌。 */
  public static final String COOKIE_NAME = "emp_media";

  private MediaSession() {
  }
}