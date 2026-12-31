package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import io.github.strongerwe.viewslide.spi.*;
import java.lang.foreign.MemorySegment;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 用可注入故障的明场句柄验证调色协商、缓存隔离和异常后的原图。
 *
 * <p>类型：class；源文件：SqrayColorTest.java</p>
 * <p>创建时间：2026/12/31 23:54</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
class SqrayColorTest {
  private static final DziRenderer VIEWER = DziRenderer.defaults();
  private static final RenderOptions RAW = RenderOptions.auto();
  private static final RenderOptions REAL = RAW.withStyle("sqray.real");
  private static final RenderOptions GORGEOUS =
      RAW.withStyle("sqray.gorgeous").withMode(RenderMode.NATIVE);
  private static final RegionRequest REGION = RegionRequest.rgb8(0, 0, 16, 16, 16, 16);
  @TempDir Path directory;
  private final FakeLibrary lib = new FakeLibrary();

  /**
   * 模拟仅影响当前句柄的厂商开关，允许静默忽略设置或复位。
   *
   * <p>类型：class；源文件：SqrayColorTest.java</p>
   * <p>创建时间：2026/12/31 23:54</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/31
   */
  private static final class FakeLibrary implements SqrayAccess {
    int style, reads, changes, closes;
    boolean noEffect, stuck, broken;

    @Override
    public MemorySegment open(Path file) {
      return MemorySegment.ofAddress(1);
    }

    @Override
    public void close(MemorySegment handle) {
      closes++;
    }

    @Override
    public SqrayLibrary.Info inspect(MemorySegment handle) {
      var meta =
          new SlideMetadata(
              "sqray",
              List.of(new Level(32, 32, 1, 1)),
              OptionalDouble.empty(),
              OptionalDouble.empty(),
              Set.of(),
              "source-rgb");
      return new SqrayLibrary.Info(meta, 16, 16, OptionalDouble.empty());
    }

    @Override
    public void correct(MemorySegment handle, boolean enabled, int value) {
      changes++;
      if (enabled && !noEffect) {
        style = value;
      }
      if (!enabled && !stuck) {
        style = 0;
      }
    }

    @Override
    public void read(
        MemorySegment handle, MemorySegment dst, LevelWindow window, SqrayLibrary.Info info) {
      if (window.width() == 16) {
        reads++;
        if (broken) {
          throw new SlideException(DECODE_FAILED, "sqray-tile", "sqray");
        }
      }
      for (long i = 0; i < dst.byteSize(); i += 4) {
        dst.set(JAVA_BYTE, i, (byte) style);
        dst.set(JAVA_BYTE, i + 3, (byte) -1);
      }
    }
  }

  private SlideEngine engine(boolean colors, long cache) {
    var provider =
        new SlideProvider() {
          @Override
          public ProviderDescriptor descriptor() {
            return new SqraySlideProvider().descriptor();
          }

          @Override
          public Availability availability(RuntimeContext runtime) {
            return new Availability(true, "fixture");
          }

          @Override
          public ProbeResult probe(ProbeInput input) {
            return new ProbeResult(90, true);
          }

          @Override
          public SlideDecoder open(ResolvedSource source, OpenOptions options) {
            return new SqrayDecoder(lib, source.entry(), colors);
          }
        };
    return SlideEngine.builder().services(null).register(provider).cacheBytes(cache).build();
  }

  private SlideSession open(SlideEngine engine) throws Exception {
    var file = Files.writeString(directory.resolve("synthetic.sdpc"), "fixture");
    return engine.open(SlideSource.file(file), OpenOptions.provider("sqray"));
  }

  private static RenderedRegion region(SlideSession s, RenderOptions options) {
    return VIEWER.renderRegion(s, REGION, options);
  }

  @Test
  void unavailableAndIneffectiveCorrectionAreNeverAdvertised() throws Exception {
    for (boolean enabled : List.of(false, true)) {
      lib.noEffect = true;
      try (var e = engine(enabled, 0);
          var s = open(e)) {
        assertEquals(SlideCapabilities.basic(), s.capabilities());
        assertEquals(
            UNSUPPORTED_FEATURE, assertThrows(SlideException.class, () -> region(s, REAL)).code());
        assertEquals(0, lib.reads);
        assertEquals(enabled, lib.changes > 0);
      }
    }
  }

  @Test
  void requestsCacheSeparatelyAndRejectUnknownCombinationsBeforeRead() throws Exception {
    try (var e = engine(true, 1 << 20);
        var s = open(e)) {
      int changes = lib.changes;
      for (var option :
          List.of(
              REAL.withGamma(1.2),
              REAL.withMode(RenderMode.SOFTWARE),
              RAW.withGamma(1.2),
              RAW.withStyle("sqray.unknown"),
              RAW.withStyle("sqray.lut"))) {
        assertEquals(
            UNSUPPORTED_FEATURE,
            assertThrows(SlideException.class, () -> region(s, option)).code());
      }
      assertEquals(0, e.cacheLookups());
      assertEquals(0, lib.reads);
      assertEquals(changes, lib.changes);
      for (var options : List.of(REAL, GORGEOUS, RAW)) {
        var result = region(s, options);
        assertFalse(result.summary().cacheHit());
        assertEquals(options == REAL ? 1 : options == GORGEOUS ? 2 : 0, result.pixels().rgb(0, 0));
        assertEquals(
            options == RAW ? List.of() : List.of(RenderStep.NATIVE_STATE),
            result.summary().steps());
        assertEquals(options, result.summary().options());
        assertEquals(0, lib.style);
      }
      assertTrue(region(s, REAL).summary().cacheHit());
      assertEquals(3, lib.reads);
      assertEquals(changes + 4, lib.changes);
    }
    assertEquals(1, lib.closes);
  }

  @Test
  void retriesAfterReadFailureAndDetectsIgnoredSetter() throws Exception {
    try (var e = engine(true, 1 << 20);
        var s = open(e)) {
      lib.noEffect = true;
      assertEquals(DECODE_FAILED, assertThrows(SlideException.class, () -> region(s, REAL)).code());
      assertEquals(0, lib.reads);
      lib.noEffect = false;
      lib.broken = true;
      assertEquals("sqray-tile", assertThrows(SlideException.class, () -> region(s, REAL)).stage());
      assertEquals(0, lib.style);
      lib.broken = false;
      assertEquals(0, s.readRegion(REGION).rgb(0, 0));
      assertFalse(region(s, REAL).summary().cacheHit());
      assertTrue(region(s, REAL).summary().cacheHit());
      assertEquals(3, lib.reads);
      assertEquals(0, e.inFlightBytes());
      assertEquals(0, SqrayDecoder.inFlightBytes());
    }
  }

  @Test
  void silentRestoreFailurePoisonsHandleAndKeepsPrimaryFailure() throws Exception {
    for (boolean broken : List.of(false, true)) {
      lib.style = 0;
      lib.stuck = false;
      lib.broken = false;
      try (var e = engine(true, 1 << 20);
          var s = open(e)) {
        lib.stuck = true;
        lib.broken = broken;
        var ex = assertThrows(SlideException.class, () -> region(s, GORGEOUS));
        if (broken) {
          assertEquals(DECODE_FAILED, ex.code());
          assertEquals(STATE_RESTORE_FAILED, ((SlideException) ex.getSuppressed()[0]).code());
        } else {
          assertEquals(STATE_RESTORE_FAILED, ex.code());
        }
        assertThrows(SlideException.class, () -> s.readRegion(REGION));
        assertEquals(0, e.activeSessions());
        assertEquals(0, e.inFlightBytes());
      }
    }
    assertEquals(2, lib.closes);
  }

  @Test
  void failedCalibrationCannotLeakAnOpenHandle() throws Exception {
    lib.stuck = true;
    try (var e = engine(true, 0)) {
      assertEquals(STATE_RESTORE_FAILED, assertThrows(SlideException.class, () -> open(e)).code());
      assertEquals(0, e.activeSessions());
      assertEquals(1, lib.closes);
    }
  }

  @Test
  void restorationMarkerAndReturnedPixelsOverlap() throws Exception {
    try (var decoder = new SqrayDecoder(lib, directory, true)) {
      decoder.capabilities();
      assertEquals(3 + 7 * 64, decoder.decodePeakBytes(new LevelWindow(0, 0, 0, 1, 1)));
      assertEquals(7 * 256, decoder.decodePeakBytes(new LevelWindow(0, 0, 0, 16, 16)));
    }
  }

  @Test
  void checksColorResourceAndAllReferences() throws Exception {
    Path service = directory.resolve("libsqrayslideservice.so");
    assertEquals(
        "sqray-missing-dependency",
        assertThrows(SlideException.class, () -> SqrayLibrary.verifyColorFile(service)).stage());
    Files.writeString(directory.resolve("3d.bin"), "invalid");
    assertEquals(
        "sqray-digest",
        assertThrows(SlideException.class, () -> SqrayLibrary.verifyColorFile(service)).stage());
    var ref = new Properties();
    assertThrows(AssertionError.class, () -> SqrayColorReference.validate(ref, 1));
    for (String area : List.of("tile", "cross", "interior")) {
      ref.setProperty("level.0." + area, "a".repeat(64));
      ref.setProperty("color.0." + area + ".real", "b".repeat(64));
      ref.setProperty("color.0." + area + ".gorgeous", "c".repeat(64));
    }
    SqrayColorReference.validate(ref, 1);
    ref.setProperty("color.0.cross.gorgeous", "b".repeat(64));
    assertThrows(AssertionError.class, () -> SqrayColorReference.validate(ref, 1));
  }

  @Test
  void concurrentRequestsNeverShareColor() throws Exception {
    try (var e = engine(true, 0);
        var s = open(e);
        var pool = Executors.newFixedThreadPool(6)) {
      var requests = new ArrayList<Future<Integer>>();
      for (int i = 0; i < 60; i++) {
        var opt = List.of(RAW, REAL, GORGEOUS).get(i % 3);
        requests.add(
            pool.submit(
                () ->
                    opt == RAW
                        ? s.readRegion(REGION).rgb(0, 0)
                        : region(s, opt).pixels().rgb(0, 0)));
      }
      for (int i = 0; i < requests.size(); i++) {
        assertEquals(i % 3, requests.get(i).get(10, TimeUnit.SECONDS));
      }
      assertEquals(60, lib.reads);
      assertEquals(0, lib.style);
    }
  }
}
