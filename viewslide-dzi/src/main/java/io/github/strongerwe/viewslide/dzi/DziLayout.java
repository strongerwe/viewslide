package io.github.strongerwe.viewslide.dzi;

import io.github.strongerwe.viewslide.api.PlaneSelection;
import java.util.Objects;

/**
 * 定义场景、平面、重叠和编码共用的展示布局。
 *
 * <p>类型：record；源文件：DziLayout.java</p>
 * <p>创建时间：2026/12/28 15:07</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record DziLayout(
    int tileSize, int overlap, String format, int quality, int scene, PlaneSelection plane) {
  public DziLayout {
    if (tileSize < 1
        || overlap < 0
        || overlap >= tileSize
        || quality < 1
        || quality > 100
        || scene < 0
        || !("jpg".equals(format) || "png".equals(format))) {
      throw new IllegalArgumentException("DZI layout");
    }
    Objects.requireNonNull(plane);
  }

  public static DziLayout jpeg(int size, int overlap) {
    return new DziLayout(size, overlap, "jpg", 90, 0, PlaneSelection.DEFAULT);
  }

  public static DziLayout png(int size, int overlap) {
    return new DziLayout(size, overlap, "png", 100, 0, PlaneSelection.DEFAULT);
  }

  public static int maxLevel(long width, long height) {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("DZI dimensions");
    }
    return 64 - Long.numberOfLeadingZeros(Math.max(width, height) - 1);
  }
}
