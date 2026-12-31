package io.github.strongerwe.viewslide.api;

/**
 * 对展示目标执行编码并校验厂商压缩结果。
 *
 * <p>类型：interface；源文件：ImageCodec.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public interface ImageCodec {
  String version();

  byte[] encode(PixelBuffer pixels, TileTarget tile);

  void verify(byte[] bytes, TileTarget tile, int width, int height);
}
