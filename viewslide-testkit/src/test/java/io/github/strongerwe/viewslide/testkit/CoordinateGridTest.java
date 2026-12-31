package io.github.strongerwe.viewslide.testkit;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * 按独立的已知坐标核对合成图的白边、斜线和位置标记。
 *
 * <p>类型：class；源文件：CoordinateGridTest.java</p>
 * <p>创建时间：2026/12/28 15:07</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class CoordinateGridTest {
  @Test
  void gridMarkers() {
    assertEquals(0xffffff, CoordinateGrid.rgb(2, 0));
    assertEquals(0xff0000, CoordinateGrid.rgb(20, 20));
    assertEquals(0x100100, CoordinateGrid.rgb(512, 32));
  }
}
