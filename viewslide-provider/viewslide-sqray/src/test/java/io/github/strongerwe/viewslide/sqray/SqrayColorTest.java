package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static org.junit.jupiter.api.Assertions.*;

import acceptance.CheckReference;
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
    boolean noEffect, stuck, broken, fractional;
    LevelWindow lastWindow;
    MemorySegment lastBuffer, failedBuffer;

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
      var levels = new ArrayList<Level>();
      levels.add(new Level(32, 32, 1, 1));
      if (fractional) {
        levels.add(SqrayGeometry.level(16, 16, 3, 3, 0.4));
      }
      var meta =
          new SlideMetadata(
              "sqray",
              levels,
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
      lastWindow = window;
      lastBuffer = dst;
      if (window.width() == 16) {
        reads++;
        if (broken) {
          failedBuffer = dst;
          throw new SlideException(DECODE_FAILED, "sqray-tile", "sqray");
        }
      }
      for (long i = 0; i < dst.byteSize(); i += 4) {
        if (fractional) {
          dst.set(JAVA_BYTE, i, (byte) (10 * (window.x() + i / 4 % window.width())));
          dst.set(JAVA_BYTE, i + 1, (byte) (10 * (window.y() + i / 4 / window.width())));
          dst.set(JAVA_BYTE, i + 2, (byte) window.level());
        } else {
          dst.set(JAVA_BYTE, i, (byte) style);
        }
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
  void fractionalNativeScaleClipsPaddingAndReleasesBgra() throws Exception {
    lib.fractional = true;
    try (var e = engine(false, 0);
        var s = open(e)) {
      assertEquals(new Level(13, 13, 2.5, 2.5), s.metadata().levels().get(1));
      var pixels = s.readRegion(RegionRequest.rgb8(25, 25, 7, 7, 2, 2));
      assertEquals(new LevelWindow(1, 10, 10, 3, 3), lib.lastWindow);
      assertFalse(lib.lastBuffer.scope().isAlive());
      // 每轴覆盖 [10,11.4) 和 [11.4,12.8)，对应 100、110、120 的加权均值为 103、116。
      assertEquals(0x016767, pixels.rgb(0, 0));
      assertEquals(0x016774, pixels.rgb(1, 0));
      assertEquals(0x017467, pixels.rgb(0, 1));
      assertEquals(0x017474, pixels.rgb(1, 1));
      assertEquals(0, SqrayDecoder.inFlightBytes());
      assertEquals(0, e.inFlightBytes());
    }
    assertEquals(1, lib.closes);
    assertEquals(0, SqrayDecoder.activeHandles());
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
      assertFalse(lib.failedBuffer.scope().isAlive());
      assertFalse(lib.lastBuffer.scope().isAlive());
      assertEquals(0, SqrayDecoder.inFlightBytes());
      assertEquals(0, e.inFlightBytes());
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
        assertFalse(region(s, REAL).summary().cacheHit());
        assertTrue(region(s, REAL).summary().cacheHit());
        lib.stuck = true;
        lib.broken = broken;
        var ex = assertThrows(SlideException.class, () -> region(s, GORGEOUS));
        if (broken) {
          assertEquals(DECODE_FAILED, ex.code());
          assertEquals(STATE_RESTORE_FAILED, ((SlideException) ex.getSuppressed()[0]).code());
        } else {
          assertEquals(STATE_RESTORE_FAILED, ex.code());
        }
        long lookups = e.cacheLookups();
        assertEquals(
            SESSION_CLOSED, assertThrows(SlideException.class, () -> region(s, REAL)).code());
        assertEquals(lookups, e.cacheLookups());
        assertEquals(
            SESSION_CLOSED, assertThrows(SlideException.class, () -> s.readRegion(REGION)).code());
        assertEquals(0, e.activeSessions());
        assertEquals(0, e.inFlightBytes());
        assertEquals(0, SqrayDecoder.activeHandles());
        assertEquals(0, SqrayDecoder.inFlightBytes());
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
    assertThrows(IllegalArgumentException.class, () -> CheckReference.validateColors(ref, 1));
    for (String area : List.of("tile", "cross", "interior")) {
      ref.setProperty("level.0." + area, "a".repeat(64));
      ref.setProperty("color.0." + area + ".real", "b".repeat(64));
      ref.setProperty("color.0." + area + ".gorgeous", "c".repeat(64));
    }
    CheckReference.validateColors(ref, 1);
    ref.setProperty("color.0.cross.gorgeous", "b".repeat(64));
    assertThrows(IllegalArgumentException.class, () -> CheckReference.validateColors(ref, 1));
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
