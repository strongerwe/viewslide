package io.github.strongerwe.viewslide.api;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * 检查紧密像素行步幅及底层数组的所有权。
 *
 * <p>类型：class；源文件：PixelBufferTest.java</p>
 * <p>创建时间：2026/12/28 15:07</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class PixelBufferTest {
  @Test
  void ownsPixels() {
    byte[] rgb = {1, 2, 3, 4, 5, 6};
    var result = new PixelBuffer(2, 1, rgb);
    rgb[0] = 0;
    result.bytes()[1] = 0;
    assertEquals(6, result.stride());
    assertEquals(0x010203, result.rgb(0, 0));
  }
}
