package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.lang.foreign.MemorySegment;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 核对原生层比例、右下补白、坐标窄化和不透明 BGRA 的通道映射。
 *
 * <p>类型：class；源文件：SqrayWindowTest.java</p>
 * <p>创建时间：2026/12/31 22:15</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
class SqrayWindowTest {
  @Test
  void scaleAndPadding() {
    assertEquals(new Level(1001, 769, 64, 64), SqrayGeometry.level(1024, 1024, 23, 255, 1.0 / 64));
    assertEquals(new Level(4096, 3073, 16, 16), SqrayGeometry.level(4096, 3328, 0, 255, 0.0625));
    assertEquals(
        INVALID_METADATA,
        assertThrows(SlideException.class, () -> SqrayGeometry.level(10, 8, 10, 0, 0.5)).code());
    for (double s : new double[] {Double.NaN, 0, -1, 2, Double.POSITIVE_INFINITY}) {
      assertEquals(
          INVALID_METADATA,
          assertThrows(SlideException.class, () -> SqrayGeometry.level(10, 8, 0, 0, s)).code());
    }
  }

  @Test
  void neverNarrowOrAllocateOutsideTheBindingRange() {
    var levels = List.of(new Level(1L << 32, 1L << 32, 1, 1));
    for (var w :
        List.of(
            new LevelWindow(0, 2147483648L, 0, 16, 1),
            new LevelWindow(0, 0, 2147483648L, 16, 1),
            new LevelWindow(0, 2147483640L, 0, 16, 1))) {
      assertEquals(
          UNSUPPORTED_FEATURE,
          assertThrows(SlideException.class, () -> SqrayGeometry.check(w, levels)).code());
    }
    assertEquals(
        RESOURCE_LIMIT,
        assertThrows(
                SlideException.class,
                () -> SqrayGeometry.check(new LevelWindow(0, 0, 0, 50000, 50000), levels))
            .code());
    assertEquals(
        OUT_OF_BOUNDS,
        assertThrows(
                SlideException.class,
                () ->
                    SqrayGeometry.check(
                        new LevelWindow(0, 9, 0, 2, 1), List.of(new Level(10, 1, 1, 1))))
            .code());
    SqrayGeometry.check(new LevelWindow(0, 0, 0, 0, 0), levels);
  }

  @Test
  void bgraOrderAndLifetime() {
    byte[] src = {3, 2, 1, -1, (byte) 255, 0, (byte) 128, -1};
    byte[] result = SqrayGeometry.toRgb(MemorySegment.ofArray(src), 2);
    src[0] = 0;
    assertArrayEquals(new byte[] {1, 2, 3, (byte) 128, 0, (byte) 255}, result);
    src[3] = 0;
    assertEquals(
        DECODE_FAILED,
        assertThrows(SlideException.class, () -> SqrayGeometry.toRgb(MemorySegment.ofArray(src), 2))
            .code());
  }

  @Test
  void nativeFeatureChecksPrecedeLoading() {
    assertFalse(SqrayLibrary.compatible(new RuntimeContext("Linux", "amd64")));
    assertFalse(SqrayLibrary.compatible(new RuntimeContext("Mac OS X", "aarch64")));
    assertTrue(SqrayLibrary.compatible(new RuntimeContext("Linux", "aarch64")));
  }
}
