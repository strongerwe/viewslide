package io.github.strongerwe.viewslide.api;

/**
 * 以原图跨度与输出尺寸的有理比定义固定采样网格。
 *
 * <p>类型：record；源文件：SamplingGrid.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record SamplingGrid(Rect0 extent, int width, int height, boolean clipLastSample) {
  public SamplingGrid {
    if (width < 1 || height < 1) {
      throw new SlideException(ErrorCode.INVALID_REQUEST, "grid");
    }
  }

  public static SamplingGrid clipped(long x, long y, long step, int width, int height) {
    try {
      return new SamplingGrid(
          new Rect0(x, y, Math.multiplyExact(step, width), Math.multiplyExact(step, height)),
          width,
          height,
          true);
    } catch (ArithmeticException e) {
      throw new SlideException(ErrorCode.INVALID_REQUEST, "grid");
    }
  }
}
