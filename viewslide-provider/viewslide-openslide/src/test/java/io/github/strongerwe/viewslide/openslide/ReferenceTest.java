package io.github.strongerwe.viewslide.openslide;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import io.github.strongerwe.viewslide.spi.*;
import java.io.ByteArrayInputStream;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * 依据预先登记的独立参考核对授权 SVS 的两层位置、边缘及关联图。
 *
 * <p>类型：class；源文件：ReferenceTest.java</p>
 * <p>创建时间：2026/12/28 15:26</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class ReferenceTest {
  private final Properties ref = new Properties();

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

  @Test
  void svs() throws Exception {
    try (var data = Files.newInputStream(Path.of(System.getProperty("openslide.reference")))) {
      ref.load(data);
    }
    assertEquals("true", ref.getProperty("authorized"));
    assertTrue(value("tolerance") >= 0 && value("tolerance") <= 4);
    var source = SlideSource.file(Path.of(System.getProperty("openslide.sample")));
    try (var engine = SlideEngine.builder().build();
        var session = engine.open(source, OpenOptions.defaults())) {
      var info = session.metadata();
      assertEquals("aperio", session.metadataExtension(OpenSlideProvider.VENDOR).orElseThrow());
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
    }
    assertEquals(0, OpenSlideProvider.active());
  }
}
