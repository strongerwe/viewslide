package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.LevelWindow;

/**
 * 持有原生压缩块及其覆盖范围的副本。
 *
 * <p>类型：record；源文件：EncodedBlock.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record EncodedBlock(LevelWindow window, String format, byte[] bytes) {
  public EncodedBlock {
    bytes = bytes.clone();
  }

  @Override
  public byte[] bytes() {
    return bytes.clone();
  }
}
