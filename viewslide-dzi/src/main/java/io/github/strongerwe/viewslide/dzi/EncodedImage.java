package io.github.strongerwe.viewslide.dzi;

import io.github.strongerwe.viewslide.api.RenderSummary;

/**
 * 保存编码后的展示瓦片及其执行摘要。
 *
 * <p>类型：record；源文件：EncodedImage.java</p>
 * <p>创建时间：2026/12/28 15:19</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record EncodedImage(
    String format, int width, int height, byte[] bytes, RenderSummary summary) {
  public EncodedImage {
    bytes = bytes.clone();
  }

  @Override
  public byte[] bytes() {
    return bytes.clone();
  }
}
