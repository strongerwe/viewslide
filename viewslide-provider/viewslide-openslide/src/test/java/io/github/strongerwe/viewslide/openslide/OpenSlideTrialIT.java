package io.github.strongerwe.viewslide.openslide;

import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.openslide.OpenSlide;

/**
 * 仅按试读清单比对本地切片，结果不计入 SVS 正式验收。
 *
 * <p>类型：class；源文件：OpenSlideTrialIT.java</p>
 * <p>创建时间：2027/01/01 00:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2027/01/01
 */
class OpenSlideTrialIT {
  @Test
  void trial() throws Exception {
    OpenSlideReference.run(true);
  }

  // 仅在原生层与 DZI 网格严格重合时做逐像素比较，不把同库复读当作独立标定。
  static void compareNative(SlideSession session, DziRenderer viewer, DziLayout layout)
      throws Exception {
    var info = session.metadata();
    var desc = viewer.describe(info, layout);
    int matched = 0, windows = 0;
    long pixels = 0;
    try (var direct = new OpenSlide(new File(System.getProperty("openslide.sample")))) {
      assertEquals(direct.getLevelCount(), info.levels().size());
      for (int i = 0; i < direct.getLevelCount(); i++) {
        long w = direct.getLevelWidth(i), h = direct.getLevelHeight(i);
        double down = direct.getLevelDownsample(i);
        assertEquals(new Level(w, h, down, down), info.levels().get(i));
        long step = (long) down;
        if (down != step
            || Long.bitCount(step) != 1
            || w != Math.ceilDiv(info.width(), step)
            || h != Math.ceilDiv(info.height(), step)) {
          continue;
        }
        matched++;
        int z = desc.maxLevel() - Long.numberOfTrailingZeros(step);
        int size = layout.tileSize();
        var addresses = new LinkedHashSet<TileAddress>();
        addresses.add(new TileAddress(z, w / 2 / size, h / 2 / size));
        addresses.add(new TileAddress(z, (w - 1) / size, (h - 1) / size));
        for (var address : addresses) {
          long x = address.column() * size, y = address.row() * size;
          int width = (int) Math.min(size, w - x), height = (int) Math.min(size, h - y);
          var nativeImage = direct.readRegion(x * step, y * step, i, width, height);
          var roi = session.readRegion(RegionRequest.rgb8(desc.grid(address)));
          var tile = viewer.readTile(session, layout, address, RenderOptions.auto());
          assertTrue(tile.summary().steps().isEmpty());
          assertFalse(tile.summary().cacheHit());
          var png = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
          compare(nativeImage, roi, png);
          windows++;
          pixels += (long) width * height;
        }
      }
    }
    assertTrue(matched > 0);
    System.out.printf(
        "OpenSlide trial grid: %d/%d aligned levels, %d regions, %d PNG, %d pixels per path,"
            + " differences=0%n",
        matched, info.levels().size(), windows, windows, pixels);
  }

  private static void compare(BufferedImage reference, PixelBuffer roi, BufferedImage png) {
    assertNotNull(png);
    int width = reference.getWidth(), height = reference.getHeight();
    assertEquals(width, roi.width());
    assertEquals(height, roi.height());
    assertEquals(width, png.getWidth());
    assertEquals(height, png.getHeight());
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        int argb = reference.getRGB(x, y);
        int alpha = argb >>> 24;
        int expected = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
          // 直接按白色背景的加权和计算，允许原生边缘有透明像素。
          int sample = argb >> shift & 255;
          expected |= ((sample * alpha + 255 * (255 - alpha) + 127) / 255) << shift;
        }
        if (roi.rgb(x, y) != expected || (png.getRGB(x, y) & 0xffffff) != expected) {
          fail("Native window, ROI and PNG differ");
        }
      }
    }
  }
}
