package io.github.strongerwe.viewslide.api;

import java.util.Objects;

/**
 * 保存按行紧密排列且独立持有的 RGB8 像素。
 *
 * <p>类型：class；源文件：PixelBuffer.java</p>
 * <p>创建时间：2026/12/28 15:07</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class PixelBuffer {
  private final int width, height;
  private final byte[] rgb;
  private final String colorSpace;

  public PixelBuffer(int width, int height, byte[] rgb) {
    this(width, height, rgb, "sRGB");
  }

  public PixelBuffer(int width, int height, byte[] rgb, String colorSpace) {
    if (width <= 0
        || height <= 0
        || Math.multiplyExact(Math.multiplyExact(width, height), 3) != rgb.length) {
      throw new IllegalArgumentException("RGB8 dimensions");
    }
    this.width = width;
    this.height = height;
    this.rgb = rgb.clone();
    this.colorSpace = Objects.requireNonNull(colorSpace);
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  public String colorSpace() {
    return colorSpace;
  }

  public int stride() {
    return width * 3;
  }

  public byte[] bytes() {
    return rgb.clone();
  }

  public int rgb(int x, int y) {
    int i = Objects.checkIndex(y, height) * stride() + Objects.checkIndex(x, width) * 3;
    return ((rgb[i] & 255) << 16) | ((rgb[i + 1] & 255) << 8) | (rgb[i + 2] & 255);
  }
}
