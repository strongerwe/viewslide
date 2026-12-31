package io.github.strongerwe.viewslide.dzi;

import io.github.strongerwe.viewslide.api.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.*;
import javax.imageio.stream.*;

/**
 * 使用内存流编码 JPEG 和 PNG 并检查厂商输出尺寸与格式。
 *
 * <p>类型：class；源文件：ImageIoCodec.java</p>
 * <p>创建时间：2026/12/28 15:19</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class ImageIoCodec implements ImageCodec {
  @Override
  public String version() {
    return "imageio-1";
  }

  @Override
  public byte[] encode(PixelBuffer pixels, TileTarget tile) {
    var image = new BufferedImage(pixels.width(), pixels.height(), BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < pixels.height(); y++) {
      for (int x = 0; x < pixels.width(); x++) {
        image.setRGB(x, y, pixels.rgb(x, y));
      }
    }
    var writer = ImageIO.getImageWritersByFormatName(tile.format()).next();
    var data = new ByteArrayOutputStream();
    try (var output = new MemoryCacheImageOutputStream(data)) {
      writer.setOutput(output);
      var params = writer.getDefaultWriteParam();
      if (tile.format().equals("jpg")) {
        params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        params.setCompressionQuality(tile.quality() / 100f);
      }
      writer.write(null, new IIOImage(image, null, null), params);
      output.flush();
      return data.toByteArray();
    } catch (IOException ex) {
      throw new SlideException(ErrorCode.DECODE_FAILED, "encode");
    } finally {
      writer.dispose();
    }
  }

  @Override
  public void verify(byte[] bytes, TileTarget tile, int width, int height) {
    try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
      var reader = ImageIO.getImageReaders(input).next();
      try {
        reader.setInput(input, true, true);
        String format = tile.format().equals("jpg") ? "JPEG" : "PNG";
        if (!format.equalsIgnoreCase(reader.getFormatName())
            || reader.getWidth(0) != width
            || reader.getHeight(0) != height
            || reader.read(0) == null) {
          throw new IOException();
        }
      } finally {
        reader.dispose();
      }
    } catch (IOException | RuntimeException e) {
      throw new SlideException(ErrorCode.DECODE_FAILED, "encoded");
    }
  }
}
