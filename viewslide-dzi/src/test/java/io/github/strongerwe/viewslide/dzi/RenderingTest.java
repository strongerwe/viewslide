package io.github.strongerwe.viewslide.dzi;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static io.github.strongerwe.viewslide.api.RenderStep.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import io.github.strongerwe.viewslide.testkit.*;
import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 用模拟厂商校验瓦片透传、调色步骤与跨引擎状态恢复。
 *
 * <p>类型：class；源文件：RenderingTest.java</p>
 * <p>创建时间：2026/12/28 15:21</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
@Timeout(15)
class RenderingTest {
  static final RenderOptions A = RenderOptions.auto().withStyle("demo.A"),
      B = A.withStyle("demo.B");
  static final DziLayout PNG = DziLayout.png(16, 0);
  static final TileAddress ADDRESS = new TileAddress(4, 0, 0);
  static final RegionRequest ROI = RegionRequest.rgb8(0, 0, 16, 16, 16, 16);
  final SlideSource source = SyntheticSlides.coordinateGrid(16, 16, 1);
  final DziRenderer renderer = DziRenderer.defaults();

  /**
   * 记录参数、临时表、句柄状态及原生执行次数的测试插件。
   *
   * <p>类型：class；源文件：RenderingTest.java</p>
   * <p>创建时间：2026/12/28 15:21</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  static class Vendor extends GridProvider {
    final RenderStep step;
    final boolean direct;
    String scope = "", state = "";
    int calls, sets, resets, tables, freed;
    boolean fail, dirty, wrong;
    String seen;
    Operation supported = Operation.TILE;
    Runnable pause = () -> {};

    Vendor(RenderStep step, boolean direct) {
      this.step = step;
      this.direct = direct;
    }

    @Override
    public String processScope() {
      return scope;
    }

    @Override
    protected SlideDecoder decoder(List<Level> levels) {
      return new VendorDecoder(levels);
    }

    /**
     * 模拟参数直传、状态设置和 BGRA 临时颜色表转换。
     *
     * <p>类型：class；源文件：RenderingTest.java</p>
     * <p>创建时间：2026/12/28 15:21</p>
     *
     * @author stronger
     * @version 0.0.1
     * @since 2026/12/28
     */
    class VendorDecoder extends GridDecoder implements StatefulRenderAccess {
      VendorDecoder(List<Level> levels) {
        super(levels);
      }

      @Override
      public SlideCapabilities capabilities() {
        return new SlideCapabilities(true, false, renderCapabilities());
      }

      @Override
      public RenderCapabilities renderCapabilities() {
        var rule =
            new RenderRule(step, Set.of("demo.A", "demo.B", ""), 1, 1, true, direct, "sRGB", "v1");
        return new RenderCapabilities(Map.of(supported, List.of(rule)), true);
      }

      @Override
      public boolean matches(RenderRequest r, RenderRule rule) {
        var tile = r.tile();
        return !direct
            || tile.format().equals("png")
                && tile.tileSize() == 16
                && tile.overlap() == 0
                && tile.quality() == 100;
      }

      @Override
      public boolean baseline() {
        return state.isEmpty();
      }

      @Override
      public void apply(RenderOptions o) {
        sets++;
        state = o.style();
        pause.run();
      }

      @Override
      public void restore() {
        resets++;
        if (!dirty) {
          state = "";
        }
      }

      @Override
      public NativeResult render(NativeRenderRequest call) {
        calls++;
        seen = step == NATIVE_STATE ? state : call.target().options().style();
        assertEquals(1, call.target().options().gamma());
        int color = seen.equals("demo.A") ? 0x800000 : 0x008000;
        if (step == NATIVE_PIXEL) {
          tables++;
        }
        try {
          if (fail) {
            throw new SlideException(DECODE_FAILED, "vendor");
          }
          int w = call.window().width(), h = call.window().height();
          byte[] data = new byte[3 * w * h];
          if (step == NATIVE_PIXEL) {
            var input = call.input();
            assertEquals(3 * w, input.stride());
            byte[] bgra = new byte[w * h * 4];
            for (int i = 0; i < w * h; i++) {
              int rgb = input.rgb(i % w, i / w);
              bgra[4 * i] = (byte) rgb;
              bgra[4 * i + 1] = (byte) (rgb >> 8);
              bgra[4 * i + 2] = (byte) (rgb >> 16);
              bgra[4 * i + 3] = -1;
            }
            for (int i = 0; i < w * h; i++) {
              data[i * 3] = (byte) ((bgra[4 * i + 2] & 255) * (color >> 16) / 255);
              data[i * 3 + 1] = (byte) ((bgra[4 * i + 1] & 255) * (color >> 8 & 255) / 255);
            }
          } else {
            for (int i = 0; i < data.length; i += 3) {
              data[i] = (byte) (color >> 16);
              data[i + 1] = (byte) (color >> 8);
            }
          }
          var pixels = new PixelBuffer(w, h, data);
          byte[] bytes = direct ? new ImageIoCodec().encode(pixels, call.target().tile()) : null;
          return new NativeResult(call, direct ? null : pixels, bytes, wrong ? "other" : "sRGB");
        } finally {
          if (step == NATIVE_PIXEL) {
            freed++;
          }
        }
      }
    }
  }

  EncodedImage tile(SlideSession session, RenderOptions options) {
    return renderer.readTile(session, PNG, ADDRESS, options);
  }

  int color(EncodedImage image) throws Exception {
    return ImageIO.read(new ByteArrayInputStream(image.bytes())).getRGB(0, 0) & 0xffffff;
  }

  @Test
  void passthrough() throws Exception {
    var vendor = new Vendor(NATIVE_ARGUMENT, true);
    var viewer =
        new DziRenderer(
            new ImageCodec() {
              @Override
              public String version() {
                return "test";
              }

              @Override
              public byte[] encode(PixelBuffer pixels, TileTarget t) {
                throw new AssertionError("double encoded");
              }

              @Override
              public void verify(byte[] data, TileTarget t, int w, int h) {
                new ImageIoCodec().verify(data, t, w, h);
              }
            });
    try (var engine = SlideEngine.builder().register(vendor).build();
        var s = engine.open(source, OpenOptions.defaults())) {
      var tile = viewer.readTile(s, PNG, ADDRESS, A);
      assertEquals(0x800000, color(tile));
      assertEquals(List.of(NATIVE_ARGUMENT), tile.summary().steps());
      assertEquals("demo.A", vendor.seen);
      assertEquals(1, vendor.calls);
      assertEquals(0, vendor.reads.get() + vendor.sets);
      assertEquals(
          UNSUPPORTED_FEATURE,
          assertThrows(
                  SlideException.class,
                  () -> viewer.renderRegion(s, ROI, A.withMode(RenderMode.NATIVE)))
              .code());
      for (var layout :
          List.of(
              DziLayout.png(16, 1),
              DziLayout.jpeg(16, 0),
              new DziLayout(16, 0, "png", 80, 0, PlaneSelection.DEFAULT))) {
        assertEquals(
            UNSUPPORTED_FEATURE,
            assertThrows(SlideException.class, () -> viewer.readTile(s, layout, ADDRESS, A))
                .code());
      }
      assertEquals(1, vendor.calls);
    }
  }

  @Test
  void useRegionWhenTileUnavailable() throws Exception {
    var vendor = new Vendor(NATIVE_ARGUMENT, false);
    vendor.supported = Operation.REGION;
    try (var engine = SlideEngine.builder().register(vendor).build();
        var s = engine.open(source, OpenOptions.defaults())) {
      var tile = tile(s, A);
      assertEquals(0x800000, color(tile));
      assertEquals(1, vendor.calls);
      assertEquals(Operation.TILE, tile.summary().operation());
    }
  }

  @Test
  void combineAndRetry() throws Exception {
    for (var step : List.of(NATIVE_ARGUMENT, NATIVE_STATE, NATIVE_PIXEL)) {
      var v = new Vendor(step, false);
      try (var engine = SlideEngine.builder().register(v).build();
          var s = engine.open(source, OpenOptions.defaults())) {
        var nativeOnly = tile(s, A.withMode(RenderMode.NATIVE));
        assertEquals(List.of(step), nativeOnly.summary().steps());
        assertEquals(0x800000, color(nativeOnly));
        assertEquals(1, v.calls);
        assertEquals(step == NATIVE_PIXEL ? 1 : 0, v.reads.get());
        assertEquals(step == NATIVE_STATE ? 1 : 0, v.sets);
        assertEquals(v.sets, v.resets);
        var adjusted = tile(s, A.withGamma(1.2));
        assertEquals(List.of(step, JAVA_PIXEL), adjusted.summary().steps());
        assertEquals(144, color(adjusted) >> 16);
        assertEquals(
            UNSUPPORTED_FEATURE,
            assertThrows(
                    SlideException.class,
                    () -> tile(s, A.withGamma(1.2).withMode(RenderMode.NATIVE)))
                .code());
        var software = tile(s, RenderOptions.auto().withMode(RenderMode.SOFTWARE).withGamma(1.2));
        assertEquals(List.of(JAVA_PIXEL), software.summary().steps());
        assertEquals(2, v.calls);
        v.fail = true;
        assertEquals(DECODE_FAILED, assertThrows(SlideException.class, () -> tile(s, A)).code());
        assertEquals(3, v.calls);
        assertEquals(v.tables, v.freed);
        assertEquals(step == NATIVE_PIXEL ? 3 : 0, v.tables);
        assertEquals(v.sets, v.resets);
      }
    }
  }

  @Test
  void nativeFailureNeverCached() {
    var v = new Vendor(NATIVE_ARGUMENT, true);
    try (var engine = SlideEngine.builder().cacheBytes(10000).register(v).build();
        var s = engine.open(source, OpenOptions.defaults())) {
      v.fail = true;
      var failure = assertThrows(SlideException.class, () -> tile(s, A));
      assertEquals("vendor", failure.stage());
      v.fail = false;
      v.wrong = true;
      assertEquals(DECODE_FAILED, assertThrows(SlideException.class, () -> tile(s, A)).code());
      v.wrong = false;
      assertFalse(tile(s, A).summary().cacheHit());
      assertTrue(tile(s, A).summary().cacheHit());
      assertEquals(3, v.calls);
    }
  }

  @Test
  void serializedColors() throws Exception {
    var v = new Vendor(NATIVE_STATE, false);
    try (var engine = SlideEngine.builder().register(v).build();
        var s = engine.open(source, OpenOptions.defaults())) {
      var entered = new CompletableFuture<Void>();
      var release = new CompletableFuture<Void>();
      v.pause =
          () -> {
            entered.complete(null);
            release.join();
          };
      var first = CompletableFuture.supplyAsync(() -> tile(s, A));
      entered.get(3, TimeUnit.SECONDS);
      var second = CompletableFuture.supplyAsync(() -> tile(s, B));
      var raw = CompletableFuture.supplyAsync(() -> s.readRegion(ROI));
      release.complete(null);
      assertEquals(0x800000, color(first.join()));
      assertEquals(0x008000, color(second.join()));
      assertEquals(0xffffff, raw.join().rgb(0, 0));
      assertEquals("", v.state);
      v.fail = true;
      assertEquals(DECODE_FAILED, assertThrows(SlideException.class, () -> tile(s, A)).code());
      assertEquals("", v.state);
      v.dirty = true;
      var error = assertThrows(SlideException.class, () -> tile(s, A));
      assertEquals(DECODE_FAILED, error.code());
      assertEquals(STATE_RESTORE_FAILED, ((SlideException) error.getSuppressed()[0]).code());
      assertEquals(SESSION_CLOSED, assertThrows(SlideException.class, s::metadata).code());
      assertEquals(1, v.closes.get());
    }
  }

  @Test
  void sharedState() throws Exception {
    var v = new Vendor(NATIVE_STATE, false);
    v.scope = UUID.randomUUID().toString();
    try (var one = SlideEngine.builder().register(v).build();
        var two = SlideEngine.builder().register(v).cacheBytes(10000).build();
        var s = one.open(source, OpenOptions.defaults());
        var t = two.open(source, OpenOptions.defaults())) {
      tile(t, A);
      assertTrue(tile(t, A).summary().cacheHit());
      var entered = new CompletableFuture<Void>();
      var release = new CompletableFuture<Void>();
      v.pause =
          () -> {
            entered.complete(null);
            release.join();
          };
      v.dirty = true;
      var first =
          CompletableFuture.supplyAsync(() -> assertThrows(SlideException.class, () -> tile(s, B)));
      entered.get(3, TimeUnit.SECONDS);
      var second =
          CompletableFuture.supplyAsync(
              () -> assertThrows(SlideException.class, () -> t.readRegion(ROI)));
      release.complete(null);
      assertEquals(STATE_RESTORE_FAILED, first.join().code());
      assertEquals(PROVIDER_UNAVAILABLE, second.join().code());
      assertEquals(0, v.reads.get());
      assertEquals(
          PROVIDER_UNAVAILABLE, assertThrows(SlideException.class, () -> tile(t, A)).code());
      assertEquals(
          PROVIDER_UNAVAILABLE,
          assertThrows(SlideException.class, () -> two.open(source, OpenOptions.defaults()))
              .code());
      try (var independent = SlideEngine.builder().register(new GridProvider()).build()) {
        assertEquals(16, independent.inspect(source, OpenOptions.defaults()).width());
      }
    }
    assertEquals(2, v.closes.get());
  }
}
