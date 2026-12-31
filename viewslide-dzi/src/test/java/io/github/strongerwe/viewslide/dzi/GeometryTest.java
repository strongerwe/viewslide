package io.github.strongerwe.viewslide.dzi;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import io.github.strongerwe.viewslide.testkit.*;
import java.io.ByteArrayInputStream;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * 以独立像素标记核对选层、合法地址、重叠与末格归一化。
 *
 * <p>类型：class；源文件：GeometryTest.java</p>
 * <p>创建时间：2026/12/28 15:18</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class GeometryTest {
  final DziRenderer renderer = DziRenderer.defaults();
  final RenderOptions raw = RenderOptions.auto();
  final GridProvider grid = new GridProvider();

  @Test
  void pyramid() throws Exception {
    try (var engine = SlideEngine.builder().register(grid).build();
        var session =
            engine.open(
                SyntheticSlides.coordinateGrid(4096, 4096, 1, 4, 16), OpenOptions.defaults())) {
      var layout = DziLayout.jpeg(256, 0);
      var desc = renderer.describe(session.metadata(), layout);
      assertEquals(12, desc.maxLevel());
      assertTrue(desc.xml().contains("Width=\"4096\""));
      for (int z : new int[] {11, 10}) {
        var tile = renderer.readTile(session, layout, new TileAddress(z, 1, 0), raw);
        assertEquals(
            z == 11 ? new LevelWindow(0, 512, 0, 512, 512) : new LevelWindow(1, 256, 0, 256, 256),
            grid.last);
        var decoded = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
        assertEquals(256, decoded.getWidth());
        assertEquals(256, decoded.getHeight());
        assertEquals(z == 11 ? 17 : 34, decoded.getRGB(20, 40) >> 16 & 255, 4);
      }
    }
  }

  @Test
  void magnificationIndependent() {
    var csp =
        new GridProvider() {
          @Override
          protected SlideDecoder decoder(List<Level> levels) {
            return new GridDecoder(levels) {
              @Override
              public SlideMetadata metadata() {
                return new SlideMetadata(
                    "demo.reader",
                    levels,
                    OptionalDouble.empty(),
                    OptionalDouble.of(40),
                    Set.of(),
                    "sRGB");
              }
            };
          }
        };
    try (var engine = SlideEngine.builder().register(csp).build();
        var session =
            engine.open(SyntheticSlides.coordinateGrid(100000, 1000, 1), OpenOptions.defaults())) {
      renderer.readTile(session, DziLayout.png(256, 0), new TileAddress(17, 1, 0), raw);
      assertEquals(new LevelWindow(0, 256, 0, 256, 256), csp.last);
    }
  }

  @Test
  void oddLastPixel() throws Exception {
    var edge =
        new GridProvider() {
          @Override
          protected int rgb(long x, long y) {
            return (x == 1000 ? 0xff0000 : 0) | (y == 768 ? 0xff00 : 0);
          }
        };
    try (var engine = SlideEngine.builder().register(edge).build();
        var session =
            engine.open(SyntheticSlides.coordinateGrid(1001, 769, 1), OpenOptions.defaults())) {
      for (int overlap = 0; overlap <= 1; overlap++) {
        var layout = DziLayout.png(256, overlap);
        var tile = renderer.readTile(session, layout, new TileAddress(9, 1, 1), raw);
        var image = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
        assertEquals(245 + overlap, image.getWidth());
        assertEquals(129 + overlap, image.getHeight());
        assertEquals(512 - 2 * overlap, edge.last.x());
        assertEquals(489 + 2 * overlap, edge.last.width());
        if (overlap == 0) {
          var roi =
              session.readRegion(RegionRequest.rgb8(SamplingGrid.clipped(512, 512, 2, 245, 129)));
          for (int y = 0; y < 129; y++) {
            for (int x = 0; x < 245; x++) {
              assertEquals(roi.rgb(x, y), image.getRGB(x, y) & 0xffffff);
            }
          }
          assertEquals(0xffff00, roi.rgb(244, 128));
          assertEquals(0xff00, roi.rgb(243, 128));
          assertEquals(0xff0000, roi.rgb(244, 127));
        }
      }
      int reads = edge.reads.get();
      for (var address : List.of(new TileAddress(9, 2, 1), new TileAddress(-1, 0, 0))) {
        assertEquals(
            OUT_OF_BOUNDS,
            assertThrows(
                    SlideException.class,
                    () -> renderer.readTile(session, DziLayout.png(256, 1), address, raw))
                .code());
      }
      assertEquals(reads, edge.reads.get());
    }
  }

  @Test
  void overlapAndStitch() throws Exception {
    try (var engine = SlideEngine.builder().register(grid).cacheBytes(4 << 20).build();
        var session =
            engine.open(SyntheticSlides.coordinateGrid(512, 512, 1), OpenOptions.defaults())) {
      var layout = DziLayout.png(256, 1);
      var full = session.readRegion(RegionRequest.rgb8(0, 0, 512, 512, 512, 512));
      for (int row = 0; row < 2; row++) {
        for (int col = 0; col < 2; col++) {
          var tile = renderer.readTile(session, layout, new TileAddress(9, col, row), raw);
          var image = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
          assertEquals(257, image.getWidth());
          assertEquals(257, image.getHeight());
          for (int y = 0; y < 256; y++) {
            for (int x = 0; x < 256; x++) {
              assertEquals(
                  full.rgb(col * 256 + x, row * 256 + y),
                  image.getRGB(x + col, y + row) & 0xffffff);
            }
          }
        }
      }
      long lookups = engine.cacheLookups();
      int reads = grid.reads.get();
      for (var address :
          List.of(
              new TileAddress(9, 2, 0),
              new TileAddress(9, 0, 2),
              new TileAddress(9, -1, 0),
              new TileAddress(10, 0, 0))) {
        assertEquals(
            OUT_OF_BOUNDS,
            assertThrows(
                    SlideException.class, () -> renderer.readTile(session, layout, address, raw))
                .code());
      }
      assertEquals(lookups, engine.cacheLookups());
      assertEquals(reads, grid.reads.get());
    }
  }
}
