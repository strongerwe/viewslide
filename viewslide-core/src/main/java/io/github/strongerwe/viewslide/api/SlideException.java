package io.github.strongerwe.viewslide.api;

/**
 * 携带稳定错误码、阶段和提供者标识，避免泄露输入路径。
 *
 * <p>类型：class；源文件：SlideException.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public class SlideException extends RuntimeException {
  private final ErrorCode code;
  private final String stage, providerId;

  public SlideException(ErrorCode code, String stage, String providerId) {
    super(code + " (" + stage + ", " + providerId + ")");
    this.code = code;
    this.stage = stage;
    this.providerId = providerId;
  }

  public SlideException(ErrorCode code, String stage) {
    this(code, stage, "core");
  }

  public ErrorCode code() {
    return code;
  }

  public String stage() {
    return stage;
  }

  public String providerId() {
    return providerId;
  }

  static SlideException wrap(Throwable error, ErrorCode fallback, String stage, String provider) {
    if (error instanceof SlideException known) {
      return known;
    }
    return new SlideException(fallback, stage, provider);
  }
}
