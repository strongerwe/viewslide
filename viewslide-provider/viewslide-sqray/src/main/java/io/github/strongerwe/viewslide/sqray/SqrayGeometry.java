package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;

import io.github.strongerwe.viewslide.api.*;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.List;

/**
 * 将 Sqray 的有效层尺寸和 BGRA 窗口转换为核心坐标与紧密 RGB8。
 *
 * <p>类型：class；源文件：SqrayGeometry.java</p>
 * <p>创建时间：2026/12/31 22:17</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
final class SqrayGeometry {
  private SqrayGeometry() {}

  static Level level(int width, int height, int right, int bottom, double factor) {
    if (width <= 0
        || height <= 0
        || right < 0
        || bottom < 0
        || right >= width
        || bottom >= height
        || !(factor > 0 && factor <= 1)
        || !Double.isFinite(1 / factor)) {
      throw new SlideException(INVALID_METADATA, "sqray-level", "sqray");
    }
    // 厂商返回本层相对于第 0 层的缩小系数。补白使用本层像素。
    return new Level(width - right, height - bottom, 1 / factor, 1 / factor);
  }

  static void check(LevelWindow w, List<Level> levels) {
    if (w.level() < 0
        || w.level() >= levels.size()
        || w.x() < 0
        || w.y() < 0
        || w.width() < 0
        || w.height() < 0) {
      throw new SlideException(OUT_OF_BOUNDS, "sqray-window", "sqray");
    }
    if (w.x() > Integer.MAX_VALUE - w.width() || w.y() > Integer.MAX_VALUE - w.height()) {
      throw new SlideException(UNSUPPORTED_FEATURE, "sqray-int32", "sqray");
    }
    var level = levels.get(w.level());
    if (w.x() + w.width() > level.width() || w.y() + w.height() > level.height()) {
      throw new SlideException(OUT_OF_BOUNDS, "sqray-window", "sqray");
    }
    if ((long) w.width() * w.height() > Integer.MAX_VALUE / 4) {
      throw new SlideException(RESOURCE_LIMIT, "sqray-bgra", "sqray");
    }
  }

  static byte[] toRgb(MemorySegment bgra, int pixels) {
    byte[] rgb = new byte[Math.multiplyExact(3, pixels)];
    int dst = 0;
    for (int i = 0; i < pixels; i++) {
      long offset = 4L * i;
      if (bgra.get(ValueLayout.JAVA_BYTE, offset + 3) != (byte) 255) {
        throw new SlideException(DECODE_FAILED, "sqray-alpha", "sqray");
      }
      rgb[dst++] = bgra.get(ValueLayout.JAVA_BYTE, offset + 2);
      rgb[dst++] = bgra.get(ValueLayout.JAVA_BYTE, offset + 1);
      rgb[dst++] = bgra.get(ValueLayout.JAVA_BYTE, offset);
    }
    return rgb;
  }
}
