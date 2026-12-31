package io.github.strongerwe.viewslide.openslide;

import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import java.io.ByteArrayInputStream;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * 在加载 OpenSlide 前校验外部参考并核对两层标记及边缘瓦片。
 *
 * <p>类型：class；源文件：OpenSlideReference.java</p>
 * <p>创建时间：2027/01/01 00:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2027/01/01
 */
final class OpenSlideReference {
  private final Properties ref = new Properties();

  static void run(boolean trial) throws Exception {
    var test = new OpenSlideReference();
    try (var data = Files.newInputStream(Path.of(System.getProperty("openslide.reference")))) {
      test.ref.load(data);
    }
    validate(test.ref, trial);
    test.compareSlide(trial);
  }

  static void validate(Properties ref, boolean trial) {
    String purpose = trial ? "trial" : "acceptance";
    assertTrue(purpose.equals(ref.getProperty("purpose")), "Expected purpose=" + purpose);
    if (trial) {
      String vendor = ref.getProperty("vendor", "");
      assertTrue(vendor.equals("aperio") || vendor.equals("hamamatsu"), "Expected trial vendor");
    } else {
      assertTrue("true".equals(ref.getProperty("authorized")), "Missing authorization");
      assertTrue("true".equals(ref.getProperty("deidentified")), "Missing deidentification");
      assertTrue("aperio".equals(ref.getProperty("vendor", "aperio")), "Expected Aperio SVS");
    }
    assertTrue(ref.getProperty("tolerance", "").matches("[0-4]"), "Invalid tolerance");
    assertTrue(ref.getProperty("thumbnail", "").matches("true|false"), "Invalid thumbnail");
    requireRgb(ref, "edge.rgb");
    long width = number(ref, "width", 1), height = number(ref, "height", 1);
    for (int i = 0; i < 2; i++) {
      String prefix = "level" + i + ".";
      long w = number(ref, prefix + "width", 1), h = number(ref, prefix + "height", 1);
      if (i == 0) {
        assertTrue(w == width && h == height, "Invalid base level");
      } else {
        assertTrue(w <= width && h <= height, "Invalid pyramid");
      }
      long x = number(ref, prefix + "x", 0), y = number(ref, prefix + "y", 0);
      long span = number(ref, prefix + "span", 1);
      assertTrue(x <= width - span && y <= height - span, "Invalid " + prefix + "window");
      requireRgb(ref, prefix + "rgb");
    }
  }

  private static long number(Properties ref, String key, long min) {
    try {
      long value = Long.parseLong(ref.getProperty(key, ""));
      assertTrue(value >= min, "Invalid " + key);
      return value;
    } catch (NumberFormatException invalid) {
      return fail("Invalid " + key);
    }
  }

  private static void requireRgb(Properties ref, String key) {
    assertTrue(ref.getProperty(key, "").matches("[0-9a-fA-F]{6}"), "Invalid " + key);
  }

  private long value(String key) {
    return Long.parseLong(ref.getProperty(key));
  }

  private void compare(int actual, String key) {
    int expected = Integer.parseInt(ref.getProperty(key), 16);
    for (int shift : new int[] {0, 8, 16}) {
      assertTrue(
          Math.abs((actual >> shift & 255) - (expected >> shift & 255)) <= value("tolerance"), key);
    }
  }

  private void compareSlide(boolean trial) throws Exception {
    var source = SlideSource.file(Path.of(System.getProperty("openslide.sample")));
    var builder = SlideEngine.builder();
    boolean ndpi = trial && "hamamatsu".equals(ref.getProperty("vendor"));
    if (ndpi) {
      // 对同一输入，默认服务发现仍拒绝未正式开放的厂商。
      try (var standard = SlideEngine.builder().build()) {
        var failure =
            assertThrows(
                SlideException.class,
                () -> standard.open(source, OpenOptions.provider("openslide")));
        assertEquals(ErrorCode.UNSUPPORTED_FORMAT, failure.code());
        assertEquals("vendor", failure.stage());
      }
      builder.services(null).register(OpenSlideProvider.withExperimentalNdpi());
    }
    try (var engine = builder.build()) {
      try (var session = engine.open(source, OpenOptions.provider("openslide"))) {
        assertEquals(1, OpenSlideProvider.active());
        var info = session.metadata();
        assertEquals(
            ref.getProperty("vendor", "aperio"),
            session.metadataExtension(OpenSlideProvider.VENDOR).orElseThrow());
        assertEquals(value("width"), info.width());
        assertEquals(value("height"), info.height());
        assertTrue(info.levels().size() >= 2);
        for (int i = 0; i < 2; i++) {
          var l = info.levels().get(i);
          String key = "level" + i;
          assertEquals(value(key + ".width"), l.width());
          assertEquals(value(key + ".height"), l.height());
          var request =
              RegionRequest.rgb8(
                  value(key + ".x"),
                  value(key + ".y"),
                  value(key + ".span"),
                  value(key + ".span"),
                  1,
                  1);
          assertTrue(value(key + ".span") >= Math.max(l.scaleX(), l.scaleY()));
          if (info.levels().size() > i + 1) {
            assertTrue(value(key + ".span") < info.levels().get(i + 1).scaleX());
          }
          compare(session.readRegion(request).rgb(0, 0), key + ".rgb");
        }
        var viewer = DziRenderer.defaults();
        var layout = DziLayout.png(256, 0);
        var target =
            new TileAddress(
                viewer.describe(info, layout).maxLevel(),
                (info.width() - 1) / 256,
                (info.height() - 1) / 256);
        var tile = viewer.readTile(session, layout, target, RenderOptions.auto());
        assertEquals(1 + (info.width() - 1) % 256, tile.width());
        assertEquals(1 + (info.height() - 1) % 256, tile.height());
        var image = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
        compare(image.getRGB(tile.width() - 1, tile.height() - 1), "edge.rgb");
        assertEquals(
            Boolean.valueOf(ref.getProperty("thumbnail")),
            session.readAssociated(AssociatedImageId.THUMBNAIL).isPresent());
        if (trial) {
          OpenSlideTrialIT.compareNative(session, viewer, layout);
        }
      }
      assertEquals(0, engine.activeSessions());
      assertEquals(0, engine.inFlightBytes());
    }
    assertEquals(0, OpenSlideProvider.active());
    System.out.printf(
        "OpenSlide %s: 2 reference levels, edge, thumbnail checked, handles=0%n",
        trial ? "trial" : "acceptance");
  }
}
