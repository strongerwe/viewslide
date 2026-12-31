package io.github.strongerwe.viewslide.dzi;

import io.github.strongerwe.viewslide.api.*;

/**
 * 复用描述文件中的图像尺寸和布局计算展示网格。
 *
 * <p>类型：record；源文件：DziDescriptor.java</p>
 * <p>创建时间：2026/12/28 15:19</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record DziDescriptor(long width, long height, DziLayout layout) {
  public int maxLevel() {
    return DziLayout.maxLevel(width, height);
  }

  public String xml() {
    return "<Image xmlns=\"http://schemas.microsoft.com/deepzoom/2008\" TileSize=\""
        + layout.tileSize()
        + "\" Overlap=\""
        + layout.overlap()
        + "\" Format=\""
        + layout.format()
        + "\"><Size Width=\""
        + width
        + "\" Height=\""
        + height
        + "\"/></Image>";
  }

  public SamplingGrid grid(TileAddress address) {
    if (address.z() < 0 || address.z() > maxLevel()) {
      throw new SlideException(ErrorCode.OUT_OF_BOUNDS, "level");
    }
    int shift = maxLevel() - address.z();
    if (shift >= 63) {
      throw new SlideException(ErrorCode.INVALID_REQUEST, "shift");
    }
    long step = 1L << shift;
    long w = Math.ceilDiv(width, step), h = Math.ceilDiv(height, step);
    long size = layout.tileSize(), overlap = layout.overlap();
    if (address.column() < 0
        || address.column() >= Math.ceilDiv(w, size)
        || address.row() < 0
        || address.row() >= Math.ceilDiv(h, size)) {
      throw new SlideException(ErrorCode.OUT_OF_BOUNDS, "tile");
    }
    long left = address.column() * size, top = address.row() * size;
    long x = Math.max(0, left - overlap), y = Math.max(0, top - overlap);
    long endX = left + Math.min(w - left, size + overlap),
        endY = top + Math.min(h - top, size + overlap);
    try {
      return SamplingGrid.clipped(
          Math.multiplyExact(x, step),
          Math.multiplyExact(y, step),
          step,
          Math.toIntExact(endX - x),
          Math.toIntExact(endY - y));
    } catch (ArithmeticException ex) {
      throw new SlideException(ErrorCode.INVALID_REQUEST, "tile");
    }
  }
}
