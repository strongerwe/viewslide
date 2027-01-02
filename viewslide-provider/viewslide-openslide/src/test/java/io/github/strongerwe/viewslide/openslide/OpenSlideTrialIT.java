package io.github.strongerwe.viewslide.openslide;

import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Path;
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
  static void compareNative(
      SlideSession session,
      DziRenderer viewer,
      DziLayout layout,
      Path sample,
      Optional<PixelBuffer> thumbnail)
      throws Exception {
    var info = session.metadata();
    var desc = viewer.describe(info, layout);
    var outside =
        new TileAddress(desc.maxLevel(), Math.ceilDiv(info.width(), layout.tileSize()), 0);
    assertEquals(
        ErrorCode.OUT_OF_BOUNDS,
        assertThrows(
                SlideException.class,
                () -> viewer.readTile(session, layout, outside, RenderOptions.auto()))
            .code());
    assertEquals(
        ErrorCode.OUT_OF_BOUNDS,
        assertThrows(
                SlideException.class,
                () -> session.readRegion(RegionRequest.rgb8(info.width(), 0, 1, 1, 1, 1)))
            .code());
    int matched = 0, windows = 0;
    long pixels = 0;
    try (var direct = new OpenSlide(sample.toFile())) {
      assertEquals(direct.getLevelCount(), info.levels().size());
      compareAssociated(direct, info, thumbnail);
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
          // 取绑定直接写入的预乘 ARGB，独立于插件的 Raster 提取和 ICC 色彩模型。
          int[] argb = new int[width * height];
          direct.paintRegionARGB(argb, x * step, y * step, i, width, height);
          var roi = session.readRegion(RegionRequest.rgb8(desc.grid(address)));
          var tile = viewer.readTile(session, layout, address, RenderOptions.auto());
          assertTrue(tile.summary().steps().isEmpty());
          assertFalse(tile.summary().cacheHit());
          var png = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
          compare(argb, width, height, roi, png);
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

  private static void compareAssociated(
      OpenSlide direct, SlideMetadata info, Optional<PixelBuffer> thumbnail) throws IOException {
    // 仅比对关联图清单和缩略图，不解码标签或宏观图，也不将实际名称写入失败报告。
    var images = direct.getAssociatedImages();
    assertEquals(images.size(), info.associated().size());
    for (var id : info.associated()) {
      assertTrue(images.containsKey(id.value()), "Associated image list differs");
    }
    var nativeThumbnail = images.get(AssociatedImageId.THUMBNAIL.value());
    assertEquals(nativeThumbnail != null, thumbnail.isPresent());
    if (nativeThumbnail == null) {
      return;
    }
    var reference = nativeThumbnail.toBufferedImage();
    var pixels = thumbnail.orElseThrow();
    int w = reference.getWidth(), h = reference.getHeight();
    assertEquals(w, pixels.width());
    assertEquals(h, pixels.height());
    int[] row = new int[w];
    for (int y = 0; y < h; y++) {
      reference.getRaster().getDataElements(0, y, w, 1, row);
      for (int x = 0; x < w; x++) {
        if (pixels.rgb(x, y) != onWhite(row[x])) {
          fail("Native thumbnail and SDK differ");
        }
      }
    }
    System.out.printf("OpenSlide trial thumbnail: %d pixels, differences=0%n", (long) w * h);
  }

  private static int onWhite(int argb) {
    // 预乘通道不超过 alpha，三个通道分别补白，相加不会进位。
    return (argb & 0xffffff) + (255 - (argb >>> 24)) * 0x010101;
  }

  private static void compare(
      int[] reference, int width, int height, PixelBuffer roi, BufferedImage png) {
    assertNotNull(png);
    assertEquals(width, roi.width());
    assertEquals(height, roi.height());
    assertEquals(width, png.getWidth());
    assertEquals(height, png.getHeight());
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        int expected = onWhite(reference[y * width + x]);
        if (roi.rgb(x, y) != expected || (png.getRGB(x, y) & 0xffffff) != expected) {
          fail("Native window, ROI and PNG differ");
        }
      }
    }
  }
}
