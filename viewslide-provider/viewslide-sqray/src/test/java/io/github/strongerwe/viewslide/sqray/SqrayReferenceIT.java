package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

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
    var ref = loadReference();
    assertEquals(
        "acceptance", ref.getProperty("purpose"), "Local trial cannot qualify as acceptance");
    assertEquals("true", ref.getProperty("authorized"), "Missing authorization");
    assertEquals("true", ref.getProperty("deidentified"), "Missing deidentification");
    compare(ref);
  }

  private static Path requiredFile(String property) {
    var file = Path.of(System.getProperty(property, ""));
    assertTrue(Files.isRegularFile(file) && Files.isReadable(file), "Missing file: " + property);
    return file;
  }

  static Properties loadReference() throws IOException {
    Properties ref = new Properties();
    try (var in = Files.newInputStream(requiredFile("sqray.reference"))) {
      ref.load(in);
    }
    return ref;
  }

  static String digest(byte[] bytes) throws NoSuchAlgorithmException {
    return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
  }

  private static void checkRegion(
      Properties ref, SlideSession session, String key, long step, long x, long y, int w, int h)
      throws Exception {
    var pixels =
        session.readRegion(RegionRequest.rgb8(x * step, y * step, w * step, h * step, w, h));
    assertEquals(w, pixels.width());
    assertEquals(h, pixels.height());
    assertTrue(digest(pixels.bytes()).equals(ref.getProperty(key)), key + " RGB mismatch");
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

  static void compare(Properties ref) throws Exception {
    var input = SlideSource.file(requiredFile("sqray.sample"));
    var options = OpenOptions.provider("sqray");
    int count = Integer.parseInt(ref.getProperty("levels"));
    int tw = Integer.parseInt(ref.getProperty("tileWidth")),
        th = Integer.parseInt(ref.getProperty("tileHeight"));
    assertTrue(count >= 2 && count <= 64);
    assertTrue(tw >= 128 && th >= 128);
    String color = System.getProperty("sqray.checkColor", "false");
    assertTrue(color.equals("true") || color.equals("false"), "Invalid sqray.checkColor");
    if (color.equals("true")) {
      SqrayColorReference.validate(ref, count);
    }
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
      try (var s = engine.open(input, options)) {
        assertEquals(info, s.metadata());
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
          assertTrue(shift >= 0 && shift <= desc.maxLevel());
          long step = 1L << shift;
          assertEquals(new Level(w, h, step, step), info.levels().get(i));
          assertTrue(
              w >= 2L * tw
                  && h >= th + 128L
                  && w >= tw / 256 * 256L + 256
                  && h >= th / 256 * 256L + 256,
              "Reference grid too small");
          checkRegion(ref, s, key + "tile", step, 0, 0, tw, th);
          checkRegion(ref, s, key + "nextTile", step, tw, 0, tw, th);
          checkRegion(ref, s, key + "cross", step, tw - 128, th - 128, 256, 256);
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
        assertEquals(0, SqrayDecoder.inFlightBytes());
      }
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
          "Sqray %s: %d levels, %d regions, %d lossless tiles, 1 JPEG, handles=0, bytes=0%n",
          ref.getProperty("purpose"), count, 4 * count, 2 * count);
    }
    if (color.equals("true")) {
      SqrayColorReference.compare(ref, input, count, tw, th);
    }
  }
}
