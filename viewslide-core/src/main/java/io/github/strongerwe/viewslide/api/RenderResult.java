package io.github.strongerwe.viewslide.api;

/**
 * 携带展示桥输出的独立像素或编码数据。
 *
 * <p>类型：record；源文件：RenderResult.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RenderResult(PixelBuffer pixels, byte[] encoded, RenderSummary summary) {
  public RenderResult {
    if (encoded != null) {
      encoded = encoded.clone();
    }
  }

  @Override
  public byte[] encoded() {
    return encoded == null ? null : encoded.clone();
  }

  long size() {
    return pixels == null ? encoded.length : (long) pixels.height() * pixels.stride();
  }

  RenderResult hit() {
    return new RenderResult(pixels, encoded, summary.hit());
  }
}
