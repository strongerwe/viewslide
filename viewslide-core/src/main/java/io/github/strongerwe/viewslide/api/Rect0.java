package io.github.strongerwe.viewslide.api;

/**
 * 表达最高分辨率像素坐标下的半开矩形。
 *
 * <p>类型：record；源文件：Rect0.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record Rect0(long x, long y, long width, long height) {
  public Rect0 {
    if (width <= 0 || height <= 0) {
      throw new SlideException(ErrorCode.INVALID_REQUEST, "size");
    }
    try {
      Math.addExact(x, width);
      Math.addExact(y, height);
    } catch (ArithmeticException e) {
      throw new SlideException(ErrorCode.INVALID_REQUEST, "endpoint");
    }
  }
}
