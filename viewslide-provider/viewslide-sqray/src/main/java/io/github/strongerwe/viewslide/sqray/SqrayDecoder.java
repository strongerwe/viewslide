package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.lang.foreign.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.*;

/**
 * 持有一次 Sqray 打开的句柄，并在每次读取完成前归还原生 BGRA 缓冲。
 *
 * <p>类型：class；源文件：SqrayDecoder.java</p>
 * <p>创建时间：2026/12/31 22:18</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
final class SqrayDecoder implements SlideDecoder, StatefulRenderAccess {
  private static final int MARKER = 8;
  private static final AtomicInteger ACTIVE = new AtomicInteger();
  private static final AtomicLong BYTES = new AtomicLong();
  private final SqrayAccess library;
  private final MemorySegment handle;
  private SqrayLibrary.Info info;
  private boolean closed;
  private final boolean experimentalColor;
  private SqrayColor color;
  private RenderCapabilities render;

  SqrayDecoder(SqrayAccess library, Path file, boolean experimentalColor) {
    this.library = library;
    this.experimentalColor = experimentalColor;
    handle = library.open(file);
    ACTIVE.incrementAndGet();
  }

  static int activeHandles() {
    return ACTIVE.get();
  }

  static long inFlightBytes() {
    return BYTES.get();
  }

  private SqrayLibrary.Info info() {
    if (closed) {
      throw new SlideException(SESSION_CLOSED, "sqray-session", "sqray");
    }
    if (info == null) {
      info = library.inspect(handle);
    }
    return info;
  }

  @Override
  public synchronized SlideMetadata metadata() {
    return info().metadata();
  }

  @Override
  public SlideCapabilities capabilities() {
    return new SlideCapabilities(false, false, renderCapabilities());
  }

  @Override
  public synchronized RenderCapabilities renderCapabilities() {
    if (render == null) {
      var m = metadata();
      if (experimentalColor && m.width() >= MARKER && m.height() >= MARKER) {
        var marker =
            new LevelWindow(0, (m.width() - MARKER) / 2, (m.height() - MARKER) / 2, MARKER, MARKER);
        SqrayGeometry.check(marker, m.levels());
        color = new SqrayColor(library, handle, () -> readRgb(marker));
      }
      render = color == null ? RenderCapabilities.none() : color.capabilities();
    }
    return render;
  }

  @Override
  public synchronized boolean baseline() {
    info();
    return color != null && color.baseline();
  }

  @Override
  public synchronized void apply(RenderOptions options) {
    info();
    if (color == null) {
      throw new SlideException(UNSUPPORTED_FEATURE, "sqray-style", "sqray");
    }
    color.apply(options);
  }

  @Override
  public synchronized NativeResult render(NativeRenderRequest request) {
    if (color == null
        || !color.matches(request.target().options())
        || !render
            .rules()
            .getOrDefault(request.target().operation(), List.of())
            .contains(request.rule())) {
      throw new SlideException(DECODE_FAILED, "sqray-color-plan", "sqray");
    }
    var pixels = decode(request.window(), request.target().region().plane()).pixels();
    return new NativeResult(request, pixels, null, pixels.colorSpace());
  }

  @Override
  public synchronized void restore() {
    info();
    if (color != null) {
      color.restore();
    }
  }

  @Override
  public synchronized List<MetadataExtension<?>> extensions() {
    var details = info();
    List<MetadataExtension<?>> values = new ArrayList<>();
    values.add(extension(SqraySlideProvider.TILE_WIDTH, details.tileWidth()));
    values.add(extension(SqraySlideProvider.TILE_HEIGHT, details.tileHeight()));
    details.mppY().ifPresent(y -> values.add(extension(SqraySlideProvider.MPP_Y, y)));
    return List.copyOf(values);
  }

  private static <T> MetadataExtension<T> extension(MetadataKey<T> key, T value) {
    return new MetadataExtension<>() {
      @Override
      public MetadataKey<T> key() {
        return key;
      }

      @Override
      public T snapshot() {
        return value;
      }
    };
  }

  @Override
  public synchronized void validateWindow(LevelWindow w, PlaneSelection plane) {
    SlideDecoder.super.validateWindow(w, plane);
    SqrayGeometry.check(w, metadata().levels());
  }

  @Override
  public long decodePeakBytes(LevelWindow window) {
    // 原生 BGRA 与 RGB8 复制目标同时存活。创建 PixelBuffer 前已释放原生缓冲。
    long pixels = (long) window.width() * window.height();
    long bytes = Math.multiplyExact(7L, pixels);
    // 复位时仍持有目标 RGB8，另需一次标记窗口的 BGRA 与 RGB8。
    return render == null || render.rules().isEmpty()
        ? bytes
        : Math.max(bytes, 3L * pixels + 7L * MARKER * MARKER);
  }

  @Override
  public synchronized DecodedWindow readWindow(LevelWindow w, PlaneSelection plane) {
    return decode(w, plane);
  }

  private DecodedWindow decode(LevelWindow w, PlaneSelection plane) {
    validateWindow(w, plane);
    if (w.width() == 0 || w.height() == 0) {
      throw new SlideException(INVALID_REQUEST, "sqray-empty", "sqray");
    }
    return new DecodedWindow(
        w, new PixelBuffer(w.width(), w.height(), readRgb(w), metadata().colorSpace()));
  }

  private byte[] readRgb(LevelWindow w) {
    int pixels = Math.multiplyExact(w.width(), w.height());
    long size = 4L * pixels;
    byte[] rgb;
    BYTES.addAndGet(size);
    try (var arena = Arena.ofConfined()) {
      var buffer = arena.allocate(size, 4);
      library.read(handle, buffer, w, info());
      rgb = SqrayGeometry.toRgb(buffer, pixels);
    } finally {
      BYTES.addAndGet(-size);
    }
    return rgb;
  }

  @Override
  public synchronized void close() {
    if (!closed) {
      closed = true;
      library.close(handle);
      ACTIVE.decrementAndGet();
    }
  }
}
