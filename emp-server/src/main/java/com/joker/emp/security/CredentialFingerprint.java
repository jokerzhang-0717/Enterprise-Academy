package com.joker.emp.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

// 口令散列摘要写进令牌，改密后旧令牌立即失效
public final class CredentialFingerprint {

  private CredentialFingerprint() {
  }

  public static String of(Long userId, String passwordHash) {
    String source = userId + ":" + (passwordHash == null ? "" : passwordHash);
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(source.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is unavailable", exception);
    }
  }
}
