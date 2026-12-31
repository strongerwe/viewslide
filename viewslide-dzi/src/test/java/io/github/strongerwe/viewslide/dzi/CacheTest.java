package io.github.strongerwe.viewslide.dzi;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import io.github.strongerwe.viewslide.testkit.*;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 验证颜色计算顺序、隔离域、版本探针、淘汰和迟到结果。
 *
 * <p>类型：class；源文件：CacheTest.java</p>
 * <p>创建时间：2026/12/28 15:22</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
@Timeout(15)
class CacheTest {
  final SlideSource input = SyntheticSlides.coordinateGrid(16, 16, 1);
  final DziRenderer renderer = DziRenderer.defaults();
  final RegionRequest roi = RegionRequest.rgb8(0, 0, 16, 16, 16, 16);
  final RenderOptions raw = RenderOptions.auto();
  final GridProvider plugin = new GridProvider();

  @Test
  void order() {
    var vendor =
        new RenderingTest.Vendor(RenderStep.NATIVE_ARGUMENT, false) {
          @Override
          protected int rgb(long x, long y) {
            return x == 0 ? 0 : 0xffffff;
          }

          @Override
          protected SlideDecoder decoder(List<Level> levels) {
            return new VendorDecoder(levels) {
              @Override
              public RenderCapabilities renderCapabilities() {
                return new RenderCapabilities(
                    Map.of(
                        Operation.TILE,
                        List.of(
                            new RenderRule(
                                RenderStep.NATIVE_ARGUMENT,
                                Set.of(""),
                                1,
                                2,
                                false,
                                false,
                                "sRGB",
                                "1"))),
                    true);
              }
            };
          }
        };
    try (var engine = SlideEngine.builder().register(vendor).cacheBytes(1000).build();
        var s = engine.open(SyntheticSlides.coordinateGrid(2, 1, 1), OpenOptions.defaults())) {
      var layout = DziLayout.png(1, 0);
      var address = new TileAddress(0, 0, 0);
      var request = RegionRequest.rgb8(0, 0, 2, 1, 1, 1);
      assertEquals(
          0xb4b4b4, renderer.renderRegion(s, request, raw.withGamma(2)).pixels().rgb(0, 0));
      assertEquals(
          0xbfbfbf,
          renderer
              .renderRegion(s, request, new RenderOptions(RenderMode.SOFTWARE, "", 0, .25, 1))
              .pixels()
              .rgb(0, 0));
      try {
        var bytes = renderer.readTile(s, layout, address, raw.withGamma(2)).bytes();
        assertEquals(
            0xb4b4b4, ImageIO.read(new ByteArrayInputStream(bytes)).getRGB(0, 0) & 0xffffff);
      } catch (java.io.IOException e) {
        throw new AssertionError(e);
      }
      int count = vendor.reads.get();
      long lookups = engine.cacheLookups();
      assertEquals(
          UNSUPPORTED_FEATURE,
          assertThrows(
                  SlideException.class,
                  () ->
                      renderer.readTile(
                          s, layout, address, raw.withGamma(2).withMode(RenderMode.NATIVE)))
              .code());
      for (double g : new double[] {0, 11, Double.NaN, Double.POSITIVE_INFINITY}) {
        assertEquals(
            INVALID_REQUEST, assertThrows(SlideException.class, () -> raw.withGamma(g)).code());
      }
      for (double c : new double[] {-1, 5}) {
        assertEquals(
            INVALID_REQUEST,
            assertThrows(
                    SlideException.class, () -> new RenderOptions(RenderMode.AUTO, "", c, 0, 1))
                .code());
      }
      assertEquals(
          INVALID_REQUEST,
          assertThrows(
                  SlideException.class, () -> new RenderOptions(RenderMode.AUTO, "", 1, 1.1, 1))
              .code());
      assertEquals(lookups, engine.cacheLookups());
      assertEquals(count, vendor.reads.get());
      assertEquals(0, vendor.calls);
    }
  }

  @Test
  void identity() {
    var color = new AtomicReference<>(0);
    var grid =
        new GridProvider() {
          @Override
          protected int rgb(long x, long y) {
            return color.get();
          }
        };
    try (var engine = SlideEngine.builder().register(grid).cacheBytes(4000).build()) {
      int[] colors = {0xff0000, 0xff00, 0xff, 0xff0000};
      for (int i = 0; i < 4; i++) {
        color.set(i == 3 ? 0 : colors[i]);
        var source = input.identified(i == 2 ? "b" : "a", i == 1 ? "B" : "A", () -> "1");
        try (var s = engine.open(source, OpenOptions.defaults())) {
          var result = renderer.renderRegion(s, roi, raw);
          assertEquals(colors[i], result.pixels().rgb(0, 0));
          assertEquals(i == 3, result.summary().cacheHit());
        }
      }
      assertEquals(3, grid.reads.get());
    }
  }

  @Test
  void isolatedAndEvicted() {
    try (var engine = SlideEngine.builder().register(plugin).cacheBytes(768).build()) {
      for (int i = 0; i < 2; i++) {
        try (var s = engine.open(input, OpenOptions.defaults())) {
          var first = raw.withGamma(1.201);
          assertFalse(renderer.renderRegion(s, roi, first).summary().cacheHit());
          assertTrue(renderer.renderRegion(s, roi, first).summary().cacheHit());
          assertFalse(renderer.renderRegion(s, roi, raw.withGamma(1.204)).summary().cacheHit());
          assertFalse(renderer.renderRegion(s, roi, first).summary().cacheHit());
        }
      }
      assertEquals(6, plugin.reads.get());
    }
  }

  @Test
  void changed() {
    var rev = new AtomicReference<>("1");
    var source = input.identified("d", "id", rev::get);
    var grid =
        new GridProvider() {
          @Override
          protected int rgb(long x, long y) {
            return Integer.parseInt(rev.get());
          }
        };
    try (var engine = SlideEngine.builder().register(grid).cacheBytes(10000).build();
        var old = engine.open(source, OpenOptions.defaults())) {
      renderer.renderRegion(old, roi, raw);
      rev.set("2");
      assertEquals(
          SOURCE_CHANGED,
          assertThrows(SlideException.class, () -> renderer.renderRegion(old, roi, raw)).code());
      try (var fresh = engine.open(source, OpenOptions.defaults())) {
        assertEquals(2, renderer.renderRegion(fresh, roi, raw).pixels().rgb(0, 0));
      }
    }
  }

  @Test
  void duringRead() throws Exception {
    for (boolean timeout : List.of(false, true)) {
      var rev = new AtomicReference<>("1");
      var source = input.identified("d", "id", rev::get);
      var entered = new CompletableFuture<Void>();
      var release = new CompletableFuture<Void>();
      var grid =
          new GridProvider() {
            @Override
            protected void beforeRead(LevelWindow w) {
              entered.complete(null);
              release.join();
            }
          };
      try (var engine =
          SlideEngine.builder()
              .readTimeout(Duration.ofMillis(timeout ? 250 : 3000))
              .register(grid)
              .cacheBytes(4096)
              .build()) {
        var s = engine.open(source, OpenOptions.defaults());
        try {
          var async =
              CompletableFuture.supplyAsync(
                  () ->
                      assertThrows(SlideException.class, () -> renderer.renderRegion(s, roi, raw)));
          entered.get(3, TimeUnit.SECONDS);
          if (!timeout) {
            rev.set("2");
            release.complete(null);
          }
          assertEquals(timeout ? TIMEOUT : SOURCE_CHANGED, async.get(4, TimeUnit.SECONDS).code());
        } finally {
          release.complete(null);
          s.close();
        }
        rev.set("1");
        try (var fresh = engine.open(source, OpenOptions.defaults())) {
          assertFalse(renderer.renderRegion(fresh, roi, raw).summary().cacheHit());
        }
        assertEquals(2, grid.reads.get());
      }
    }
  }

  @Test
  void cacheParityAndVersions() throws Exception {
    byte[] reference = null;
    for (long capacity : new long[] {0, 10000}) {
      try (var engine = SlideEngine.builder().register(plugin).cacheBytes(capacity).build();
          var s = engine.open(input, OpenOptions.defaults())) {
        for (int i = 0; i < 2; i++) {
          var tile =
              renderer.readTile(
                  s, DziLayout.png(16, 0), new TileAddress(4, 0, 0), raw.withGamma(1.2));
          if (reference == null) {
            reference = tile.bytes();
          }
          assertArrayEquals(reference, tile.bytes());
          assertEquals(List.of(RenderStep.JAVA_PIXEL), tile.summary().steps());
          assertEquals(capacity > 0 && i == 1, tile.summary().cacheHit());
        }
        var alternative =
            new DziRenderer(
                new ImageCodec() {
                  @Override
                  public String version() {
                    return "alternative";
                  }

                  @Override
                  public byte[] encode(PixelBuffer p, TileTarget t) {
                    return new ImageIoCodec().encode(p, t);
                  }

                  @Override
                  public void verify(byte[] b, TileTarget t, int w, int h) {
                    throw new AssertionError();
                  }
                });
        assertFalse(
            alternative
                .readTile(s, DziLayout.png(16, 0), new TileAddress(4, 0, 0), raw.withGamma(1.2))
                .summary()
                .cacheHit());
      }
    }
  }
}
