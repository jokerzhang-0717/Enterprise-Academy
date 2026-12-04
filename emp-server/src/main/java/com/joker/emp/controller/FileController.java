package com.joker.emp.controller;

import com.joker.emp.common.ApiResponse;
import com.joker.emp.common.BizException;
import com.joker.emp.security.AdminOnly;
import com.joker.emp.security.AuthContext;
import com.joker.emp.service.MediaAccessService;
import com.joker.emp.storage.StorageService;
import io.minio.StatObjectResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/files")
public class FileController {

  /** 普通学员只能往头像目录上传；其余目录（含自定义目录名）一律要求管理员。 */
  private static final Set<String> LEARNER_FOLDERS = Set.of("avatar");
  /** 服务端转发上传只面向头像、图片、PDF 等小文件；大文件请走预签名直传。 */
  private static final long MAX_UPLOAD_BYTES = 50L * 1024 * 1024;

  private final StorageService storageService;
  private final MediaAccessService mediaAccessService;

  public FileController(StorageService storageService, MediaAccessService mediaAccessService) {
    this.storageService = storageService;
    this.mediaAccessService = mediaAccessService;
  }

  /** 小文件（头像、图片、PDF）服务端转发上传。 */
  @PostMapping("/upload")
  public ApiResponse<Map<String, Object>> upload(
      HttpServletRequest request,
      @RequestParam(value = "file", required = false) MultipartFile file,
      @RequestParam(value = "folder", required = false) String folder) {
    String normalizedFolder = folder == null ? "" : folder.trim().toLowerCase();
    if (!AuthContext.require().isAdmin()) {
      // 原来只拦 video/cover/courseware 三个目录，学员随便换个目录名就能往桶里写文件；
      // 现在改成白名单：学员只能传头像，其它目录只有管理员能写。
      if (!LEARNER_FOLDERS.contains(normalizedFolder)) {
        throw BizException.forbidden("只有管理员可以上传到该目录");
      }
    }
    if (file == null || file.isEmpty()) {
      throw new BizException("请选择要上传的文件");
    }
    if (file.getSize() > MAX_UPLOAD_BYTES) {
      throw new BizException("文件不能超过 50MB，请使用直传上传大文件");
    }
    // 返回相对地址，避免把 http://127.0.0.1:8080 写进数据库后局域网访问失效。
    return ApiResponse.ok(storageService.upload(file, folder, request.getContextPath()));
  }

  /** 大文件（课程视频）直传：服务端只签发预签名 PUT 地址，仅管理员可用。 */
  @AdminOnly
  @PostMapping("/presign-upload")
  public ApiResponse<Map<String, Object>> presignUpload(HttpServletRequest servletRequest,
      @Valid @RequestBody PresignUploadRequest request) {
    return ApiResponse.ok(storageService.presignUpload(request.fileName(),
        request.folder(), request.sha256(), request.size(), servletRequest.getContextPath(),
        request.courseCode(), request.episode()));
  }

  @AdminOnly
  @GetMapping("/presign")
  public ApiResponse<Map<String, Object>> presignDownload(@RequestParam String objectName) {
    return ApiResponse.ok(Map.of(
        "objectName", objectName,
        "url", storageService.presignDownload(objectName)
    ));
  }

  @AdminOnly
  @DeleteMapping
  public ApiResponse<Void> delete(@RequestParam String objectName) {
    storageService.delete(objectName);
    return ApiResponse.ok();
  }

  /**
   * 稳定访问地址：/api/files/view/{objectName}，支持视频播放器的 Range 分段读取。
   * 该路径需要登录：浏览器直接发起的 &lt;img&gt;/&lt;video&gt;/&lt;a download&gt; 请求带不上
   * Authorization 头，所以登录时会额外下发 HttpOnly 的媒体 Cookie（见 MediaSession），
   * 由 AuthInterceptor 在无 Bearer 时按媒体 Cookie 放行。
   */
  @GetMapping("/view/**")
  public ResponseEntity<InputStreamResource> view(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String prefix = request.getContextPath() + "/files/view/";
    String raw = uri.startsWith(prefix) ? uri.substring(prefix.length()) : uri;
    String objectName = URLDecoder.decode(raw, StandardCharsets.UTF_8);
    // 登录只是第一层；课程视频还要校验归属（是否报名、课程是否在架），见 MediaAccessService。
    mediaAccessService.assertReadable(objectName);

    StatObjectResponse stat = storageService.stat(objectName);
    String contentType = storageService.resolveContentType(objectName);
    long fileSize = stat.size();
    boolean inline = storageService.isInlineSafe(objectName);
    String fileName = storageService.objectFileName(objectName)
        .replaceAll("[\\r\\n\"\\\\]", "_");
    ByteRange range;
    try {
      range = parseRange(request.getHeader(HttpHeaders.RANGE), fileSize);
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
          .header(HttpHeaders.ACCEPT_RANGES, "bytes")
          .header(HttpHeaders.CONTENT_RANGE, "bytes */" + fileSize)
          .build();
    }

    // 固定路径（如课程封面 cover.jpg、分集 P001.mp4）会被覆盖上传；
    // 必须让浏览器重新校验，否则同名 URL 会一直命中旧缓存，上传成功也看不到新内容。
    String etag = "\"" + stat.etag() + "\"";
    if (inline && etag.equals(request.getHeader(HttpHeaders.IF_NONE_MATCH))) {
      return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
          .header(HttpHeaders.ETAG, etag)
          .header(HttpHeaders.CACHE_CONTROL, "no-cache")
          .build();
    }

    boolean partial = range != null;
    long start = partial ? range.start() : 0;
    long length = partial ? range.end() - range.start() + 1 : fileSize;
    InputStreamResource resource = new InputStreamResource(
        partial ? storageService.open(objectName, start, length) : storageService.open(objectName));

    ResponseEntity.BodyBuilder response = ResponseEntity.status(
            partial ? HttpStatus.PARTIAL_CONTENT : HttpStatus.OK)
        .header(HttpHeaders.ACCEPT_RANGES, "bytes")
        .header(HttpHeaders.CONTENT_TYPE, contentType)
        .header("X-Content-Type-Options", "nos niff")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .contentLength(length)
        .header(HttpHeaders.CACHE_CONTROL, inline ? "no-cache" : "private, no-store")
        .header(HttpHeaders.ETAG, etag)
        .header(HttpHeaders.CONTENT_DISPOSITION,
            (inline ? "inline" : "attachment") + "; filename=\"" + fileName + "\"");
    if (partial) {
      response.header(HttpHeaders.CONTENT_RANGE,
          "bytes " + range.start() + "-" + range.end() + "/" + fileSize);
    }
    return response.body(resource);
  }

  private ByteRange parseRange(String header, long fileSize) {
    if (header == null || header.isBlank()) {
      return null;
    }
    if (fileSize <= 0 || !header.startsWith("bytes=") || header.indexOf(',') >= 0) {
      throw new IllegalArgumentException("Invalid byte range");
    }

    String[] bounds = header.substring("bytes=".length()).split("-", -1);
    if (bounds.length != 2) {
      throw new IllegalArgumentException("Invalid byte range");
    }
    try {
      long start;
      long end;
      if (bounds[0].isEmpty()) {
        long suffixLength = Long.parseLong(bounds[1]);
        if (suffixLength <= 0) {
          throw new IllegalArgumentException("Invalid byte range");
        }
        start = Math.max(0, fileSize - suffixLength);
        end = fileSize - 1;
      } else {
        start = Long.parseLong(bounds[0]);
        end = bounds[1].isEmpty() ? fileSize - 1 : Long.parseLong(bounds[1]);
        if (start < 0 || start >= fileSize || end < start) {
          throw new IllegalArgumentException("Invalid byte range");
        }
        end = Math.min(end, fileSize - 1);
      }
      return new ByteRange(start, end);
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException("Invalid byte range", ex);
    }
  }

  private record ByteRange(long start, long end) {}

  public record PresignUploadRequest(@NotBlank(message = "缺少文件名") String fileName,
                                     @NotBlank(message = "缺少文件类型") String contentType,
                                     String folder,
                                     @NotBlank(message = "缺少文件摘要")
                                     @Pattern(regexp = "(?i)[0-9a-f]{64}",
                                         message = "sha256 必须为 64 位十六进制字符串")
                                     String sha256,
                                     @NotNull(message = "缺少文件大小")
                                     @Positive(message = "文件大小必须大于 0")
                                     Long size,
                                     String courseCode,
                                     Integer episode) {
  }
}
