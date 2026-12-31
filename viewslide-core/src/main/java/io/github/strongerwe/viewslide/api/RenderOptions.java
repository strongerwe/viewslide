package io.github.strongerwe.viewslide.api;

/**
 * 限定每次调用的校正风格和公共通道运算参数。
 *
 * <p>类型：record；源文件：RenderOptions.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RenderOptions(
    RenderMode mode, String style, double contrast, double brightness, double gamma) {
  public RenderOptions {
    if (mode == null
        || style == null
        || !Double.isFinite(gamma)
        || gamma <= 0
        || gamma > 10
        || !Double.isFinite(contrast)
        || contrast < 0
        || contrast > 4
        || !Double.isFinite(brightness)
        || Math.abs(brightness) > 1) {
      throw new SlideException(ErrorCode.INVALID_REQUEST, "color");
    }
  }

  public static RenderOptions auto() {
    return new RenderOptions(RenderMode.AUTO, "", 1, 0, 1);
  }

  public RenderOptions withGamma(double value) {
    return new RenderOptions(mode, style, contrast, brightness, value);
  }

  public RenderOptions withStyle(String value) {
    return new RenderOptions(mode, value, contrast, brightness, gamma);
  }

  public RenderOptions withMode(RenderMode value) {
    return new RenderOptions(value, style, contrast, brightness, gamma);
  }

  public boolean adjusted() {
    return gamma != 1 || contrast != 1 || brightness != 0;
  }
}
