package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import acceptance.CheckReference;
import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import io.github.strongerwe.viewslide.spi.*;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * 经公开接口比对独立登记的分层位置、颜色、跨块区域与 DZI 边缘。
 *
 * <p>类型：class；源文件：SqrayReferenceIT.java</p>
 * <p>创建时间：2026/12/31 22:16</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
class SqrayReferenceIT {
  @Test
  void authorizedSample() throws Exception {
    run(false);
  }

  private static Path requiredFile(String variable) {
    var file = Path.of(System.getenv().getOrDefault(variable, ""));
    assertTrue(Files.isRegularFile(file) && Files.isReadable(file), "Missing file: " + variable);
    return file;
  }

  static String digest(byte[] bytes) throws NoSuchAlgorithmException {
    return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
  }

  private static PixelBuffer checkRegion(
      Properties ref, SlideSession session, String key, long step, long x, long y, int w, int h)
      throws Exception {
    var pixels =
        session.readRegion(RegionRequest.rgb8(x * step, y * step, w * step, h * step, w, h));
    assertEquals(w, pixels.width());
    assertEquals(h, pixels.height());
    assertTrue(digest(pixels.bytes()).equals(ref.getProperty(key)), key + " RGB mismatch");
    return pixels;
  }

  private static void checkFractional(
      SlideSession session, PixelBuffer cross, long step, long x, long y) {
    var scaled =
        session.readRegion(
            RegionRequest.rgb8(x * step, y * step, 255 * step, 255 * step, 170, 170));
    assertEquals(170, scaled.width());
    assertEquals(170, scaled.height());
    // 将对照过的跨块窗口按半像素分格。每个输出像素恰覆盖 3 × 3 个等面积小格。
    for (int row = 0; row < scaled.height(); row++) {
      for (int col = 0; col < scaled.width(); col++) {
        int red = 0, green = 0, blue = 0;
        for (int j = 0; j < 3; j++) {
          for (int i = 0; i < 3; i++) {
            int rgb = cross.rgb((3 * col + i) / 2, (3 * row + j) / 2);
            red += rgb >> 16;
            green += (rgb >> 8) & 255;
            blue += rgb & 255;
          }
        }
        int expected = ((red + 4) / 9 << 16) | ((green + 4) / 9 << 8) | (blue + 4) / 9;
        assertTrue(expected == scaled.rgb(col, row), "Fractional region RGB mismatch");
      }
    }
  }

  private static void checkTile(
      Properties ref,
      DziRenderer viewer,
      SlideSession session,
      String key,
      int z,
      long col,
      long row,
      int w,
      int h)
      throws Exception {
    var tile =
        viewer.readTile(
            session, DziLayout.png(256, 0), new TileAddress(z, col, row), RenderOptions.auto());
    assertTrue(digest(pngRgb(tile, w, h)).equals(ref.getProperty(key)), key + " DZI mismatch");
  }

  static byte[] pngRgb(EncodedImage tile, int w, int h) throws IOException {
    var image = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
    assertEquals(w, image.getWidth());
    assertEquals(h, image.getHeight());
    byte[] bytes = new byte[3 * w * h];
    int offset = 0;
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        int c = image.getRGB(x, y);
        bytes[offset++] = (byte) (c >> 16);
        bytes[offset++] = (byte) (c >> 8);
        bytes[offset++] = (byte) c;
      }
    }
    return bytes;
  }

  static void run(boolean trial) throws Exception {
    var ref = CheckReference.read(System.getenv("VIEWSLIDE_SQRAY_REFERENCE"));
    boolean color =
        CheckReference.validateSqray(ref, trial, System.getenv("VIEWSLIDE_SQRAY_CHECK_COLOR"));
    var input = SlideSource.file(requiredFile("VIEWSLIDE_SQRAY_SAMPLE"));
    var library = requiredFile("VIEWSLIDE_SQRAY_LIBRARY");
    // 仅在调用公开 Provider 时设置库路径，失败退出时也要先于 Surefire 收集属性恢复现场。
    String previous = System.setProperty("sqray.library", library.toString());
    try {
      compare(ref, input, color);
    } finally {
      if (previous == null) {
        System.clearProperty("sqray.library");
      } else {
        System.setProperty("sqray.library", previous);
      }
    }
  }

  private static void compare(Properties ref, SlideSource input, boolean color) throws Exception {
    var options = OpenOptions.provider("sqray");
    int count = Integer.parseInt(ref.getProperty("levels"));
    int tw = Integer.parseInt(ref.getProperty("tileWidth")),
        th = Integer.parseInt(ref.getProperty("tileHeight"));
    var provider = new SqraySlideProvider();
    var status = provider.availability(RuntimeContext.current());
    assertTrue(status.available(), "Sqray unavailable: " + status.libraryVersion());
    try (var engine = SlideEngine.builder().services(null).register(provider).build()) {
      var info = engine.inspect(input, options);
      assertEquals(0, SqrayDecoder.activeHandles());
      assertEquals(count, info.levels().size());
      assertEquals(Double.parseDouble(ref.getProperty("mppX")), info.mpp().orElseThrow(), 1e-6);
      assertEquals(
          Double.parseDouble(ref.getProperty("objective")), info.objective().orElseThrow(), 1e-6);
      var viewer = DziRenderer.defaults();
      var desc = viewer.describe(info, DziLayout.png(256, 0));
      var s = engine.open(input, options);
      try (s) {
        assertTrue(info.equals(s.metadata()), "Inconsistent inspection and session metadata");
        assertEquals(1, SqrayDecoder.activeHandles());
        assertEquals(
            Double.parseDouble(ref.getProperty("mppY")),
            s.metadataExtension(SqraySlideProvider.MPP_Y).orElseThrow(),
            1e-6);
        assertEquals(tw, s.metadataExtension(SqraySlideProvider.TILE_WIDTH).orElseThrow());
        assertEquals(th, s.metadataExtension(SqraySlideProvider.TILE_HEIGHT).orElseThrow());
        for (int i = 0; i < count; i++) {
          String key = "level." + i + ".";
          int w = Integer.parseInt(ref.getProperty(key + "width")),
              h = Integer.parseInt(ref.getProperty(key + "height"));
          int shift = Integer.parseInt(ref.getProperty(key + "shift"));
          long step = 1L << shift;
          assertEquals(new Level(w, h, step, step), info.levels().get(i));
          checkRegion(ref, s, key + "tile", step, 0, 0, tw, th);
          checkRegion(ref, s, key + "nextTile", step, tw, 0, tw, th);
          var cross = checkRegion(ref, s, key + "cross", step, tw - 128, th - 128, 256, 256);
          checkFractional(s, cross, step, tw - 128, th - 128);
          checkRegion(ref, s, key + "edge", step, w - 128, h - 128, 128, 128);
          int z = desc.maxLevel() - shift;
          checkTile(ref, viewer, s, key + "interior", z, tw / 256, th / 256, 256, 256);
          checkTile(
              ref,
              viewer,
              s,
              key + "corner",
              z,
              (w - 1) / 256,
              (h - 1) / 256,
              (w - 1) % 256 + 1,
              (h - 1) % 256 + 1);
        }
        var address = new TileAddress(desc.maxLevel(), 0, 0);
        var tile = viewer.readTile(s, DziLayout.jpeg(256, 0), address, RenderOptions.auto());
        var decoded = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
        assertEquals(256, decoded.getWidth());
        assertEquals(256, decoded.getHeight());
        assertEquals(
            UNSUPPORTED_FEATURE,
            assertThrows(
                    SlideException.class,
                    () ->
                        viewer.readTile(
                            s,
                            DziLayout.png(256, 0),
                            address,
                            RenderOptions.auto().withStyle("sqray.real")))
                .code());
        assertEquals(
            UNSUPPORTED_FEATURE,
            assertThrows(
                    SlideException.class,
                    () ->
                        viewer.readTile(
                            s, DziLayout.png(256, 0), address, RenderOptions.auto().withGamma(1.2)))
                .code());
        assertEquals(
            OUT_OF_BOUNDS,
            assertThrows(
                    SlideException.class,
                    () -> s.readRegion(RegionRequest.rgb8(info.width(), 0, 1, 1, 1, 1)))
                .code());
        checkRegion(ref, s, "level.0.tile", 1, 0, 0, tw, th);
        assertEquals(0, SqrayDecoder.inFlightBytes());
      }
      s.close();
      assertEquals(SESSION_CLOSED, assertThrows(SlideException.class, s::metadata).code());
      assertEquals(0, engine.activeSessions());
      assertEquals(0, engine.inFlightBytes());
      assertEquals(0, SqrayDecoder.activeHandles());
      // 最粗原生层上缩小 128 × 128 至 1 × 1，峰值比 7 字节/像素少一字节时必须预拒绝。
      long span = 128L << Integer.parseInt(ref.getProperty("level." + (count - 1) + ".shift"));
      try (var limited =
              SlideEngine.builder()
                  .services(null)
                  .register(provider)
                  .maxInFlightBytes(7L * 128 * 128 - 1)
                  .build();
          var session = limited.open(input, options)) {
        assertEquals(
            RESOURCE_LIMIT,
            assertThrows(
                    SlideException.class,
                    () -> session.readRegion(RegionRequest.rgb8(0, 0, span, span, 1, 1)))
                .code());
        assertEquals(0, limited.inFlightBytes());
      }
      assertEquals(0, SqrayDecoder.activeHandles());
      assertEquals(0, SqrayDecoder.inFlightBytes());
      System.out.printf(
          "Sqray %s: %d levels, %d regions, %d lossless tiles, 1 JPEG, %d fractional, 1 retry,"
              + " handles=0, bytes=0%n",
          ref.getProperty("purpose"), count, 4 * count, 2 * count, count);
    }
    if (color) {
      SqrayColorReference.compare(ref, input, count, tw, th);
    }
  }
}
