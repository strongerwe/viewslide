package io.github.strongerwe.viewslide.dzi;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * 核对展示布局的最高层与重叠约束。
 *
 * <p>类型：class；源文件：DziLayoutTest.java</p>
 * <p>创建时间：2026/12/28 15:07</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class DziLayoutTest {
  @Test
  void layout() {
    assertEquals(12, DziLayout.maxLevel(4096, 4096));
    assertEquals(0, DziLayout.maxLevel(1, 1));
    assertThrows(IllegalArgumentException.class, () -> DziLayout.jpeg(256, 256));
  }
}
