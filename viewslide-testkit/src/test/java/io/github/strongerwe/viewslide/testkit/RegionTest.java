package io.github.strongerwe.viewslide.testkit;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * 核对补边、受检坐标、模拟窄接口及无序帧定位。
 *
 * <p>类型：class；源文件：RegionTest.java</p>
 * <p>创建时间：2026/12/28 15:18</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class RegionTest {
  @Test
  void reserveDecodePeakBeforeCallingTheProvider() {
    var plugin =
        new GridProvider() {
          @Override
          protected SlideDecoder decoder(List<Level> levels) {
            return new GridDecoder(levels) {
              @Override
              public long decodePeakBytes(LevelWindow window) {
                return 7L * window.width() * window.height();
              }
            };
          }
        };
    var source = SyntheticSlides.coordinateGrid(100, 100, 1);
    var roi = RegionRequest.rgb8(0, 0, 100, 100, 1, 1);
    try (var engine = SlideEngine.builder().register(plugin).maxInFlightBytes(69999).build();
        var session = engine.open(source, OpenOptions.defaults())) {
      assertEquals(
          RESOURCE_LIMIT, assertThrows(SlideException.class, () -> session.readRegion(roi)).code());
      assertEquals(0, plugin.reads.get());
      assertEquals(0, engine.inFlightBytes());
    }
    try (var engine = SlideEngine.builder().register(plugin).maxInFlightBytes(70000).build();
        var session = engine.open(source, OpenOptions.defaults())) {
      assertEquals(1, session.readRegion(roi).width());
      assertEquals(1, plugin.reads.get());
      assertEquals(0, engine.inFlightBytes());
    }
  }

  @Test
  void bounds() {
    var plugin = new GridProvider();
    try (var engine = SlideEngine.builder().register(plugin).maxInFlightBytes(100000).build();
        var session =
            engine.open(SyntheticSlides.coordinateGrid(1L << 32, 512, 1), OpenOptions.defaults())) {
      var roi = RegionRequest.rgb8(-10, 20, 100, 50, 100, 50);
      assertEquals(
          OUT_OF_BOUNDS, assertThrows(SlideException.class, () -> session.readRegion(roi)).code());
      assertEquals(
          INVALID_REQUEST,
          assertThrows(
                  SlideException.class, () -> RegionRequest.rgb8(Long.MAX_VALUE, 0, 1, 1, 1, 1))
              .code());
      assertEquals(
          RESOURCE_LIMIT,
          assertThrows(
                  SlideException.class,
                  () -> session.readRegion(RegionRequest.rgb8(0, 0, 500, 500, 1, 1)))
              .code());
      assertEquals(0, plugin.reads.get());
      var result = session.readRegion(roi.pad(0xffffff));
      assertEquals(15000, result.bytes().length);
      for (int y = 0; y < 50; y++) {
        for (int x = 0; x < 10; x++) {
          assertEquals(0xffffff, result.rgb(x, y));
        }
        assertEquals(CoordinateGrid.rgb(0, y + 20), result.rgb(10, y));
      }
      assertEquals(0xffffff, session.readRegion(RegionRequest.rgb8(1, 0, 1, 1, 1, 1)).rgb(0, 0));
      assertTrue(session.readAssociated(AssociatedImageId.LABEL).isEmpty());
      assertEquals(16, session.readRegion(RegionRequest.rgb8(1L << 31, 0, 16, 1, 16, 1)).width());
      assertEquals(1L << 31, plugin.last.x());
      var zoom = RegionRequest.rgb8(0, 20, 2, 1, 4, 1);
      assertEquals(
          INVALID_REQUEST,
          assertThrows(SlideException.class, () -> session.readRegion(zoom)).code());
      assertEquals(4, session.readRegion(zoom.upscale()).width());
    }
  }

  @Test
  void narrow() {
    var limited =
        new GridProvider() {
          @Override
          protected SlideDecoder decoder(List<Level> levels) {
            return new GridDecoder(levels) {
              @Override
              public void validateWindow(LevelWindow w, PlaneSelection p) {
                if (w.x() > Integer.MAX_VALUE) {
                  throw new SlideException(UNSUPPORTED_FEATURE, "binding");
                }
              }
            };
          }
        };
    try (var engine = SlideEngine.builder().register(limited).build();
        var session =
            engine.open(SyntheticSlides.coordinateGrid(1L << 32, 1, 1), OpenOptions.defaults())) {
      assertEquals(
          UNSUPPORTED_FEATURE,
          assertThrows(
                  SlideException.class,
                  () -> session.readRegion(RegionRequest.rgb8(1L << 31, 0, 16, 1, 16, 1)))
              .code());
      assertEquals(0, limited.reads.get());
      assertEquals(0, engine.inFlightBytes());
    }
  }

  @Test
  void shuffledFrames() {
    var index = new LinkedHashMap<BlockAddress, Integer>();
    for (int layer : new int[] {2, 0, 1}) {
      for (int block : new int[] {3, 1, 0, 2}) {
        index.put(new BlockAddress(layer, block % 2, block / 2), layer * 10 + block + 1);
      }
    }
    var frames =
        new GridProvider() {
          @Override
          protected int rgb(long x, long y) {
            var marker = index.get(new BlockAddress(last.level(), x / 256, y / 256));
            if (marker == null) {
              throw new SlideException(INCOMPLETE_SOURCE, "frame");
            }
            return marker;
          }
        };
    try (var engine = SlideEngine.builder().register(frames).build();
        var session =
            engine.open(
                SyntheticSlides.coordinateGrid(2048, 2048, 1, 2, 4), OpenOptions.defaults())) {
      var roi = RegionRequest.rgb8(240, 240, 32, 32, 32, 32);
      var pixels = session.readRegion(roi);
      for (int y = 0; y < 32; y++) {
        for (int x = 0; x < 32; x++) {
          assertEquals(1 + x / 16 + 2 * (y / 16), pixels.rgb(x, y));
        }
      }
      index.remove(new BlockAddress(0, 1, 1));
      assertEquals(
          INCOMPLETE_SOURCE,
          assertThrows(SlideException.class, () -> session.readRegion(roi)).code());
    }
  }
}
