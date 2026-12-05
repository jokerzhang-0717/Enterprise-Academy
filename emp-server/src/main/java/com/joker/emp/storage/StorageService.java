package com.joker.emp.storage;

import com.joker.emp.common.BizException;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.SetBucketPolicyArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import jakarta.annotation.PostConstruct;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * MinIO 文件存储：上传、预签名、下载、删除。
 * 数据库里保存稳定的 /api/files/view/{objectName} 地址，避免预签名 URL 过期。
 */
@Slf4j
@Service
public class StorageService {

    /** 只允许业务需要的文件类型，避免上传 HTML/SVG/脚本后在应用同源执行。 */
  private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.ofEntries(
      Map.entry(".jpg", "image/jpeg"),
      Map.entry(".jpeg", "image/jpeg"),
      Map.entry(".png", "image/png"),
      Map.entry(".gif", "image/gif"),
      Map.entry(".webp", "image/webp"),
      Map.entry(".bmp", "image/bmp"),
      Map.entry(".mp4", "video/mp4"),
      Map.entry(".webm", "video/webm"),
      Map.entry(".ogg", "video/ogg"),
      Map.entry(".mov", "video/quicktime"),
      Map.entry(".mp3", "audio/mpeg"),
      Map.entry(".wav", "audio/wav"),
      Map.entry(".m4a", "audio/mp4"),
      Map.entry(".pdf", "application/pdf"),
      Map.entry(".doc", "application/msword"),
      Map.entry(".docx",
          "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
      Map.entry(".xls", "application/vnd.ms-excel"),
      Map.entry(".xlsx",
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
      Map.entry(".ppt", "application/vnd.ms-powerpoint"),
      Map.entry(".pptx",
          "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
      Map.entry(".txt", "text/plain"),
      Map.entry(".zip", "application/zip"),
      Map.entry(".rar", "application/vnd.rar")
  );

  private static final Set<String> ALLOWED_FOLDERS = Set.of(
      "avatar", "cover", "video", "courseware", "attachment", "notice", "common", "misc");

  private final MinioClient client;
  private final MinioProperties properties;

  public StorageService(MinioClient client, MinioProperties properties) {
    this.client = client;
    this.properties = properties;
  }

  @PostConstruct
  public void ensureBucket() {
    String bucket = properties.getBucket();
    try {
      boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
      if (!exists) {
        client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        log.info("MinIO bucket created: {}", bucket);
      }
      if (properties.isPublicRead()) {
        client.setBucketPolicy(SetBucketPolicyArgs.builder()
            .bucket(bucket)
            .config(publicReadPolicy(bucket))
            .build());
      }
    } catch (Exception ex) {
      log.warn("MinIO 初始化失败（请确认服务已启动且账号正确）：{}", ex.getMessage());
    }
  }

  public Map<String, Object> upload(MultipartFile file, String folder, String publicBaseUrl) {
    if (file == null || file.isEmpty()) {
      throw new BizException("请选择要上传的文件");
    }
    String contentType = resolveContentType(file.getOriginalFilename());
    String resolvedFolder = normalizeFolder(folder);
    String sha256 = sha256(file);
    String objectName = buildObjectName(file.getOriginalFilename(), sha256, file.getSize(),
        resolvedFolder);
    boolean deduplicated = reuseExisting(objectName, file.getSize());
    if (!deduplicated) {
      try (InputStream in = file.getInputStream()) {
        client.putObject(PutObjectArgs.builder()
            .bucket(properties.getBucket())
            .object(objectName)
            .stream(in, file.getSize(), -1)
            .contentType(contentType)
            .build());
      } catch (Exception ex) {
        log.error("文件上传失败 object={}", objectName, ex);
        throw new BizException(500, "文件上传失败，请稍后重试");
      }
    }
    Map<String, Object> result = describe(objectName, file.getOriginalFilename(), file.getSize(),
        contentType, publicBaseUrl);
    result.put("sha256", sha256);
    result.put("deduplicated", deduplicated);
    return result;
  }

  /** 内容寻址直传：相同文件（sha256 + size + 扩展名）只保留一份，后续上传直接复用。
   *  传 courseCode 时按课程分文件夹存放，与历史导入数据保持一致：
   *  - 封面（folder=cover）：video/import/&lt;code&gt;/cover&lt;ext&gt;
   *  - 分集（episode&gt;0）：video/import/&lt;code&gt;/P&lt;n&gt;&lt;ext&gt; */
  public Map<String, Object> presignUpload(String fileName, String folder,
                                           String sha256, Long size, String publicBaseUrl,
                                           String courseCode, Integer episode) {
    String resolvedContentType = resolveContentType(fileName);
    String resolvedFolder = normalizeFolder(folder);
    String normalizedSha256 = normalizeSha256(sha256);
    long fileSize = requireSize(size);
    boolean hasCourseCode = courseCode != null && !courseCode.isBlank();
    boolean episodePath = hasCourseCode && episode != null && episode > 0;
    boolean coverPath = hasCourseCode && !episodePath && "cover".equals(resolvedFolder);
    String objectName;
    if (episodePath) {
      objectName = buildEpisodeObjectName(courseCode, episode, fileName);
    } else if (coverPath) {
      objectName = buildCoverObjectName(courseCode, fileName);
    } else {
      objectName = buildObjectName(fileName, normalizedSha256, fileSize, resolvedFolder);
    }
    // 结构化课程路径（video/import/<code>/cover.* 与 P<n>.*）是可覆盖的固定路径，不做内容去重
    boolean deduplicated = !(episodePath || coverPath) && reuseExisting(objectName, fileSize);

    Map<String, Object> result = describe(objectName, fileName, fileSize, resolvedContentType,
        publicBaseUrl);
    result.put("sha256", normalizedSha256);
    result.put("deduplicated", deduplicated);
    if (deduplicated) {
      return result;
    }
    try {
      String uploadUrl = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
          .method(Method.PUT)
          .bucket(properties.getBucket())
          .object(objectName)
          .expiry(properties.getPresignExpiryMinutes(), TimeUnit.MINUTES)
          .build());
      result.put("uploadUrl", uploadUrl);
      result.put("method", "PUT");
      return result;
    } catch (Exception ex) {
      log.error("生成上传地址失败 object={}", objectName, ex);
      throw new BizException(500, "生成上传地址失败，请稍后重试");
    }
  }

  public String presignDownload(String objectName) {
    String safeObjectName = requireObjectName(objectName);
    try {
      return client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
          .method(Method.GET)
          .bucket(properties.getBucket())
          .object(safeObjectName)
          .expiry(properties.getPresignExpiryMinutes(), TimeUnit.MINUTES)
          .build());
    } catch (Exception ex) {
      log.error("生成下载地址失败 object={}", safeObjectName, ex);
      throw new BizException(500, "生成下载地址失败，请稍后重试");
    }
  }

  public void delete(String objectName) {
    if (objectName == null || objectName.isBlank()) {
      return;
    }
    String safeObjectName = requireObjectName(objectName);
    // 去重对象的 objectName 由内容哈希生成，可能被多条业务记录共用；删除任一引用都不能移除物理文件。
    if (isDeduplicatedObject(safeObjectName)) {
      log.info("跳过删除共享内容对象 object={}", safeObjectName);
      return;
    }
    try {
      client.removeObject(RemoveObjectArgs.builder()
          .bucket(properties.getBucket())
          .object(safeObjectName)
          .build());
    } catch (Exception ex) {
      log.error("文件删除失败 object={}", safeObjectName, ex);
      throw new BizException(500, "文件删除失败，请稍后重试");
    }
  }

  public InputStream open(String objectName) {
    String safeObjectName = requireObjectName(objectName);
    try {
      return client.getObject(GetObjectArgs.builder()
          .bucket(properties.getBucket())
          .object(safeObjectName)
          .build());
    } catch (Exception ex) {
      log.debug("读取文件失败 object={}", safeObjectName, ex);
      throw BizException.notFound("文件不存在");
    }
  }

  public InputStream open(String objectName, long offset, long length) {
    String safeObjectName = requireObjectName(objectName);
    try {
      return client.getObject(GetObjectArgs.builder()
          .bucket(properties.getBucket())
          .object(safeObjectName)
          .offset(offset)
          .length(length)
          .build());
    } catch (Exception ex) {
      log.debug("分段读取文件失败 object={}", safeObjectName, ex);
      throw BizException.notFound("文件不存在");
    }
  }

  public StatObjectResponse stat(String objectName) {
    String safeObjectName = requireObjectName(objectName);
    try {
      return client.statObject(StatObjectArgs.builder()
          .bucket(properties.getBucket())
          .object(safeObjectName)
          .build());
    } catch (Exception ex) {
      log.debug("读取文件元数据失败 object={}", safeObjectName, ex);
      throw BizException.notFound("文件不存在");
    }
  }

  /** 按扩展名解析受信任的 Content-Type，不能使用上传时客户端声明的类型。 */
  public String resolveContentType(String fileName) {
    String extension = extension(fileName);
    String contentType = ALLOWED_CONTENT_TYPES.get(extension);
    if (contentType == null) {
      throw new BizException("不支持的文件类型");
    }
    return contentType;
  }

  /** 只有图片、音视频和 PDF 允许内联展示，其余一律作为附件下载。 */
  public boolean isInlineSafe(String fileName) {
    String contentType = ALLOWED_CONTENT_TYPES.get(extension(fileName));
    return contentType != null && (contentType.startsWith("image/")
        || contentType.startsWith("video/")
        || contentType.startsWith("audio/")
        || "application/pdf".equals(contentType));
  }

  public String objectFileName(String objectName) {
    String safeObjectName = requireObjectName(objectName);
    return safeObjectName.substring(safeObjectName.lastIndexOf('/') + 1);
  }

  public String directUrl(String objectName) {
    String endpoint = properties.getEndpoint().replaceAll("/+$", "");
    return endpoint + "/" + properties.getBucket() + "/" + encodePath(objectName);
  }

  private Map<String, Object> describe(String objectName, String originalName, Long size,
      String contentType, String publicBaseUrl) {
    String base = publicBaseUrl == null ? "" : publicBaseUrl.replaceAll("/+$", "");
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("objectName", objectName);
    result.put("fileName", originalName);
    result.put("size", size);
    result.put("contentType", contentType);
    result.put("url", base + "/files/view/" + encodePath(objectName));
    result.put("directUrl", directUrl(objectName));
    result.put("presignedUrl", presignDownload(objectName));
    return result;
  }

  /**
   * 统一按内容寻址命名，相同文件只存一份：
   * - 视频、封面等：video/import/<sha256>-<size><ext>
   * - 头像：cover/import/<sha256>-<size><ext>
   * 扩展名参与 key，保证 Content-Type 与内联展示策略可按后缀正确解析。
   */
  private String buildObjectName(String originalName, String sha256, long size, String folder) {
    String ext = extension(originalName);
    if ("avatar".equals(folder)) {
      return "cover/import/" + sha256 + "-" + size + ext;
    }
    return "video/import/" + sha256 + "-" + size + ext;
  }

  /** 课程代号直接作为 MinIO 目录名，因此允许中英文、数字、下划线与短横线，
   *  其余字符（空格、斜杠、标点等）一律剔除；超长截断到列宽 64。 */
  private String sanitizeCourseCode(String courseCode) {
    String code = courseCode.trim().replaceAll("[^\\p{L}\\p{N}_-]", "");
    if (code.isEmpty()) {
      throw new BizException("课程代号请填写中英文、数字、下划线或短横线，例如 Java入门 或 java2026");
    }
    return code.length() > 64 ? code.substring(0, 64) : code;
  }

  /** 课程封面固定路径：video/import/<code>/cover<ext>，可覆盖上传，与历史导入数据一致。 */
  private String buildCoverObjectName(String courseCode, String originalName) {
    return "video/import/" + sanitizeCourseCode(courseCode) + "/cover" + extension(originalName);
  }

  /** 课程分集固定路径：video/import/<code>/P<n><ext>，可覆盖上传，与历史导入数据一致。 */
  private String buildEpisodeObjectName(String courseCode, int episode, String originalName) {
    return "video/import/" + sanitizeCourseCode(courseCode)
        + "/P" + String.format("%03d", episode) + extension(originalName);
  }

  /** 已存在同内容对象时直接复用；大小不一致视为对象损坏或哈希冲突，禁止覆盖共享文件。 */
  private boolean reuseExisting(String objectName, long expectedSize) {
    StatObjectResponse existing = findObject(objectName);
    if (existing == null) {
      return false;
    }
    if (existing.size() != expectedSize) {
      throw new BizException(409, "文件内容校验冲突，请重试或联系管理员");
    }
    log.info("复用已有内容对象 object={} size={}", objectName, expectedSize);
    return true;
  }

  /** 返回 null 表示对象不存在；其它 MinIO 错误按 500 处理，避免把网络故障当成未上传。 */
  private StatObjectResponse findObject(String objectName) {
    try {
      return client.statObject(StatObjectArgs.builder()
          .bucket(properties.getBucket())
          .object(objectName)
          .build());
    } catch (ErrorResponseException ex) {
      if ("NoSuchKey".equals(ex.errorResponse().code())) {
        return null;
      }
      log.error("检查文件是否存在失败 object={}", objectName, ex);
      throw new BizException(500, "检查文件是否存在失败，请稍后重试");
    } catch (Exception ex) {
      log.error("检查文件是否存在失败 object={}", objectName, ex);
      throw new BizException(500, "检查文件是否存在失败，请稍后重试");
    }
  }

  private String sha256(MultipartFile file) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      try (InputStream in = new DigestInputStream(file.getInputStream(), digest)) {
        byte[] buffer = new byte[8192];
        while (in.read(buffer) != -1) {
          // 仅计算摘要，不暂存文件
        }
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException ex) {
      throw new BizException(500, "服务端不支持 SHA-256，无法完成去重校验");
    } catch (Exception ex) {
      log.error("计算文件摘要失败", ex);
      throw new BizException(500, "计算文件摘要失败，请稍后重试");
    }
  }

  private String normalizeSha256(String sha256) {
    if (sha256 == null || !sha256.matches("(?i)[0-9a-f]{64}")) {
      throw new BizException("sha256 必须为 64 位十六进制字符串");
    }
    return sha256.toLowerCase(Locale.ROOT);
  }

  private long requireSize(Long size) {
    if (size == null || size <= 0) {
      throw new BizException("缺少有效的文件大小");
    }
    return size;
  }

  private boolean isDeduplicatedObject(String objectName) {
    // 内容寻址对象（<hash>-<size><ext>）可能被多条业务记录共用，删除时需保护
    String last = objectName.substring(objectName.lastIndexOf('/') + 1);
    return last.matches("[0-9a-f]{64}-\\d+\\.[a-z0-9]+");
  }

  private String normalizeFolder(String folder) {
    if (folder == null || folder.isBlank()) {
      return "misc";
    }
    String cleaned = folder.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/_-]", "");
    if (cleaned.isEmpty()) {
      return "misc";
    }
    if (!ALLOWED_FOLDERS.contains(cleaned)) {
      throw new BizException("不支持的文件目录");
    }
    return cleaned;
  }

  private String extension(String name) {
    if (name == null) {
      return "";
    }
    String clean = name.replace('\\', '/');
    int slash = clean.lastIndexOf('/');
    if (slash >= 0) {
      clean = clean.substring(slash + 1);
    }
    int dot = clean.lastIndexOf('.');
    if (dot < 0 || dot == clean.length() - 1) {
      return "";
    }
    return clean.substring(dot).toLowerCase(Locale.ROOT);
  }

  private String requireObjectName(String objectName) {
    if (objectName == null || objectName.isBlank()) {
      throw new BizException("缺少文件标识");
    }
    String name = objectName.trim();
    if (name.startsWith("/") || name.contains("..") || name.contains("\\")) {
      throw new BizException("非法的文件标识");
    }
    return name;
  }

  private String encodePath(String objectName) {
    String[] parts = objectName.split("/");
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < parts.length; i++) {
      if (i > 0) {
        sb.append('/');
      }
      sb.append(URLEncoder.encode(parts[i], StandardCharsets.UTF_8).replace("+", "%20"));
    }
    return sb.toString();
  }

  private String publicReadPolicy(String bucket) {
    return """
        {
          "Version": "2012-10-17",
          "Statement": [
            {
              "Effect": "Allow",
              "Principal": {"AWS": ["*"]},
              "Action": ["s3:GetObject"],
              "Resource": ["arn:aws:s3:::%s/*"]
            }
          ]
        }
        """.formatted(bucket);
  }
}
