package io.github.strongerwe.viewslide.testkit;

import io.github.strongerwe.viewslide.api.SlideSource;
import java.nio.ByteBuffer;

/**
 * 生成只含尺寸和原生层比例的内存虚拟切片。
 *
 * <p>类型：class；源文件：SyntheticSlides.java</p>
 * <p>创建时间：2026/12/28 15:15</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class SyntheticSlides {
  private SyntheticSlides() {}

  static final int MAGIC = 0x47524944;

  public static SlideSource coordinateGrid(long width, long height, int... scales) {
    if (scales.length < 1 || scales.length > 64) {
      throw new IllegalArgumentException("scales");
    }
    var data =
        ByteBuffer.allocate(20 + 4 * scales.length).putInt(MAGIC).putLong(width).putLong(height);
    for (int scale : scales) {
      data.putInt(scale);
    }
    return SlideSource.memory(data.array());
  }

  public static GridProvider provider() {
    return new GridProvider();
  }
}
