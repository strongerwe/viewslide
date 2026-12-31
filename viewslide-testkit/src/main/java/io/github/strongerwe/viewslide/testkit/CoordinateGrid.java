package io.github.strongerwe.viewslide.testkit;

/**
 * 按原图坐标生成白边、红色斜线与位置色块。
 *
 * <p>类型：class；源文件：CoordinateGrid.java</p>
 * <p>创建时间：2026/12/28 15:07</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class CoordinateGrid {
  private CoordinateGrid() {}

  public static int rgb(long x, long y) {
    if (y < 8) {
      return 0xffffff;
    }
    if (x == y) {
      return 0xff0000;
    }
    return (int) (((x / 32 & 255) << 16) | ((y / 32 & 255) << 8));
  }
}
