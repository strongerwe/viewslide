package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 声明本次厂商调用实际完成的处理、覆盖和输出内容。
 *
 * <p>类型：record；源文件：NativeResult.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record NativeResult(
    NativeRenderRequest performed, PixelBuffer pixels, byte[] encoded, String colorSpace) {
  public NativeResult {
    if (encoded != null) {
      encoded = encoded.clone();
    }
  }

  @Override
  public byte[] encoded() {
    return encoded == null ? null : encoded.clone();
  }
}
