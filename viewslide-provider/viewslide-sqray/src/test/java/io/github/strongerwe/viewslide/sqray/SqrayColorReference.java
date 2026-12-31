package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static io.github.strongerwe.viewslide.sqray.SqraySlideProvider.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * 将厂商独立参考与同一网格的无损瓦片和展示区域逐项比较。
 *
 * <p>类型：class；源文件：SqrayColorReference.java</p>
 * <p>创建时间：2026/12/31 23:56</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
final class SqrayColorReference {
  private static final DziRenderer VIEWER = DziRenderer.defaults();
  private static final DziLayout LAYOUT = DziLayout.png(256, 0);
  private static final RenderOptions RAW = RenderOptions.auto();
  private static final RenderOptions A = RAW.withStyle(REAL);
  private static final RenderOptions B = RAW.withStyle(GORGEOUS).withMode(RenderMode.NATIVE);
  private static final List<RenderOptions> STYLES = List.of(A, B);

  private SqrayColorReference() {}

  private static void summary(RenderSummary actual, RenderOptions options, Operation operation) {
    assertEquals(options, actual.options());
    assertEquals(operation, actual.operation());
    assertEquals(SqrayLibrary.VERSION, actual.libraryVersion());
    assertEquals("source-rgb", actual.colorSpace());
    assertEquals(List.of(RenderStep.NATIVE_STATE), actual.steps());
    assertFalse(actual.cacheHit());
  }

  private static String key(int i, String area, RenderOptions options) {
    if (options.style().isEmpty()) {
      return "level." + i + "." + area;
    }
    return "color." + i + "." + area + "." + (options.style().equals(REAL) ? "real" : "gorgeous");
  }

  private static void check(Properties ref, int i, String area, RenderOptions options, byte[] rgb)
      throws Exception {
    var key = key(i, area, options);
    assertTrue(SqrayReferenceIT.digest(rgb).equals(ref.getProperty(key)), key + " RGB mismatch");
  }

  static void validate(Properties ref, int levels) {
    for (String area : List.of("tile", "cross", "interior")) {
      boolean distinguishable = false;
      for (int i = 0; i < levels; i++) {
        var distinct = new HashSet<String>();
        for (var options : List.of(RAW, A, B)) {
          var name = key(i, area, options);
          var hash = ref.getProperty(name, "");
          assertTrue(hash.matches("[a-f0-9]{64}"), "Missing or invalid " + name);
          distinct.add(hash);
        }
        distinguishable |= distinct.size() == 3;
      }
      assertTrue(distinguishable, "Choose distinguishable markers for " + area);
    }
  }

  static void compare(Properties ref, SlideSource input, int count, int tw, int th)
      throws Exception {
    var provider = SqraySlideProvider.withExperimentalColor();
    var selected = OpenOptions.provider("sqray");
    try (var engine = SlideEngine.builder().services(null).register(provider).build();
        var session = engine.open(input, selected)) {
      var max = VIEWER.describe(session.metadata(), LAYOUT).maxLevel();
      for (int i = 0; i < count; i++) {
        int shift = Integer.parseInt(ref.getProperty("level." + i + ".shift"));
        long step = 1L << shift;
        var block = RegionRequest.rgb8(0, 0, tw * step, th * step, tw, th);
        var cross =
            RegionRequest.rgb8(
                (tw - 128) * step, (th - 128) * step, 256 * step, 256 * step, 256, 256);
        var address = new TileAddress(max - shift, tw / 256, th / 256);
        for (var options : STYLES) {
          for (String area : List.of("tile", "cross")) {
            var req = area.equals("tile") ? block : cross;
            var styled = VIEWER.renderRegion(session, req, options);
            summary(styled.summary(), options, Operation.REGION);
            check(ref, i, area, options, styled.pixels().bytes());
            check(ref, i, area, RAW, session.readRegion(req).bytes());
          }
          var png = VIEWER.readTile(session, LAYOUT, address, options);
          summary(png.summary(), options, Operation.TILE);
          check(ref, i, "interior", options, SqrayReferenceIT.pngRgb(png, 256, 256));
          var raw = VIEWER.readTile(session, LAYOUT, address, RAW);
          assertTrue(raw.summary().steps().isEmpty());
          check(ref, i, "interior", RAW, SqrayReferenceIT.pngRgb(raw, 256, 256));
        }
      }
      var region = RegionRequest.rgb8(tw - 128, th - 128, 256, 256, 256, 256);
      for (var unsupported :
          List.of(
              A.withMode(RenderMode.SOFTWARE),
              A.withGamma(1.2),
              RAW.withGamma(1.2).withMode(RenderMode.SOFTWARE),
              RAW.withStyle("sqray.lut"))) {
        assertEquals(
            UNSUPPORTED_FEATURE,
            assertThrows(
                    SlideException.class, () -> VIEWER.renderRegion(session, region, unsupported))
                .code());
      }
      try (var second = engine.open(input, selected);
          var pool = Executors.newFixedThreadPool(6)) {
        List<Future<Void>> results = new ArrayList<>();
        for (int n = 0; n < 24; n++) {
          var s = n % 2 == 0 ? session : second;
          var option = List.of(A, B, RAW).get(n % 3);
          results.add(
              pool.submit(
                  () -> {
                    if (option == RAW) {
                      check(ref, 0, "cross", option, s.readRegion(region).bytes());
                    } else {
                      var r = VIEWER.renderRegion(s, region, option);
                      summary(r.summary(), option, Operation.REGION);
                      check(ref, 0, "cross", option, r.pixels().bytes());
                    }
                    return null;
                  }));
        }
        for (var result : results) {
          result.get(60, TimeUnit.SECONDS);
        }
      }
      assertEquals(0, engine.inFlightBytes());
    }
    try (var cached =
            SlideEngine.builder().services(null).register(provider).cacheBytes(4L << 20).build();
        var session = cached.open(input, selected)) {
      var address =
          new TileAddress(
              VIEWER.describe(session.metadata(), LAYOUT).maxLevel(), tw / 256, th / 256);
      for (boolean hit : List.of(false, true)) {
        for (var option : List.of(A, B, RAW)) {
          var png = VIEWER.readTile(session, LAYOUT, address, option);
          assertEquals(hit, png.summary().cacheHit());
          check(ref, 0, "interior", option, SqrayReferenceIT.pngRgb(png, 256, 256));
        }
      }
    }
    assertEquals(0, SqrayDecoder.activeHandles());
    assertEquals(0, SqrayDecoder.inFlightBytes());
    System.out.printf(
        "Sqray %s color: %d styled, %d restored, 24 concurrent, 3 cache hits, handles=0, bytes=0%n",
        ref.getProperty("purpose"), 6 * count, 6 * count);
  }
}
