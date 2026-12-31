package io.github.strongerwe.viewslide.api;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;

import io.github.strongerwe.viewslide.spi.*;
import java.math.*;
import java.util.*;

/**
 * 用同一原图网格选层、预检窗口并按有效面积采样。
 *
 * <p>类型：record；源文件：RegionPlan.java</p>
 * <p>创建时间：2026/12/28 15:14</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
record RegionPlan(
    RegionRequest request, LevelWindow window, Axis x, Axis y, long bytes, String colorSpace) {
  static RegionPlan create(SlideMetadata info, RegionRequest request, SlideDecoder decoder) {
    if (request.scene() != 0) {
      throw new SlideException(UNSUPPORTED_FEATURE, "scene");
    }
    var g = request.grid();
    var r = g.extent();
    if (!request.allowUpscale() && (r.width() < g.width() || r.height() < g.height())) {
      throw new SlideException(INVALID_REQUEST, "upscale");
    }
    int index = 0;
    for (int i = 1; i < info.levels().size(); i++) {
      var l = info.levels().get(i);
      if (fits(l.scaleX(), g.width(), r.width()) && fits(l.scaleY(), g.height(), r.height())) {
        index = i;
      }
    }
    var level = info.levels().get(index);
    try {
      var x =
          axis(r.x(), r.width(), g.width(), info.width(), level.width(), level.scaleX(), request);
      var y =
          axis(
              r.y(),
              r.height(),
              g.height(),
              info.height(),
              level.height(),
              level.scaleY(),
              request);
      var window = new LevelWindow(index, x.start, y.start, x.count, y.count);
      decoder.validateWindow(window, request.plane());
      long in = Math.multiplyExact(3L * x.count, y.count);
      long out = Math.multiplyExact(3L * g.width(), g.height());
      if (in > Integer.MAX_VALUE || out > Integer.MAX_VALUE) {
        throw new SlideException(RESOURCE_LIMIT, "array");
      }
      long decoding = in == 0 ? 0 : decoder.decodePeakBytes(window);
      if (decoding < 0) {
        throw new SlideException(RESOURCE_LIMIT, "decode-budget");
      }
      long peak = Math.max(decoding, Math.addExact(in * 2, out * 4));
      return new RegionPlan(request, window, x, y, peak, info.colorSpace());
    } catch (ArithmeticException ex) {
      throw new SlideException(INVALID_REQUEST, "geometry");
    }
  }

  private static boolean fits(double scale, int pixels, long extent) {
    return BigDecimal.valueOf(scale)
            .multiply(BigDecimal.valueOf(pixels))
            .compareTo(BigDecimal.valueOf(extent))
        <= 0;
  }

  private static Axis axis(
      long origin,
      long span,
      int out,
      long size,
      long nativeSize,
      double scale,
      RegionRequest request) {
    long end = origin + span;
    boolean clip = request.grid().clipLastSample();
    if (!request.pad()
        && (origin < 0
            || end > size
                && (!clip || origin >= size || end - size >= Math.ceilDiv(span, (long) out)))) {
      throw new SlideException(OUT_OF_BOUNDS, "region");
    }
    var factor = BigDecimal.valueOf(scale);
    long first =
        BigDecimal.valueOf(Math.clamp(origin, 0L, size))
            .divide(factor, 0, RoundingMode.FLOOR)
            .longValueExact();
    long last =
        BigDecimal.valueOf(Math.clamp(end, 0L, size))
            .divide(factor, 0, RoundingMode.CEILING)
            .longValueExact();
    boolean enlarge = span < out;
    if (enlarge && first > 0) {
      first--;
    }
    if (enlarge && last < nativeSize) {
      last++;
    }
    last = Math.min(last, nativeSize);
    long count = Math.max(0, last - first);
    if (count > Integer.MAX_VALUE) {
      throw new SlideException(RESOURCE_LIMIT, "window");
    }
    var base = factor.multiply(BigDecimal.valueOf(first));
    double offset = BigDecimal.valueOf(origin).subtract(base).doubleValue() / scale;
    double limit = BigDecimal.valueOf(size).subtract(base).doubleValue() / scale;
    return new Axis(first, (int) count, offset, span / (double) out / scale, limit, enlarge, clip);
  }

  /**
   * 将单轴输出单元映射到局部解码窗口并计算滤波权重。
   *
   * <p>类型：record；源文件：RegionPlan.java</p>
   * <p>创建时间：2026/12/28 15:14</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  record Axis(
      long start,
      int count,
      double offset,
      double step,
      double limit,
      boolean enlarge,
      boolean clip) {
    Weights weights(int index) {
      double left = offset + index * step, right = offset + (index + 1L) * step;
      if (clip) {
        right = Math.min(right, limit);
      }
      if (count == 0 || right <= 0 || left >= limit) {
        return new Weights(0, 0, 0, 0, 1, false);
      }
      if (enlarge) {
        double point = Math.clamp((left + right - 1) / 2, 0, count - 1.0);
        int from = (int) point;
        return new Weights(from, Math.min(count, from + 2), point, 0, 1, true);
      }
      return new Weights(
          Math.max(0, (int) Math.floor(left)),
          Math.min(count, (int) Math.ceil(right)),
          left,
          Math.min(right, limit),
          right - left,
          false);
    }
  }

  /**
   * 描述一个采样单元内面积或双线性插值的贡献范围。
   *
   * <p>类型：record；源文件：RegionPlan.java</p>
   * <p>创建时间：2026/12/28 15:14</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  record Weights(int from, int to, double left, double right, double total, boolean linear) {
    double at(int i) {
      return linear
          ? 1 - Math.abs(i - left)
          : Math.max(0, Math.min(i + 1.0, right) - Math.max(i, left)) / total;
    }
  }

  boolean exact() {
    return x.offset == 0
        && y.offset == 0
        && x.step == 1
        && y.step == 1
        && x.count == request.grid().width()
        && y.count == request.grid().height();
  }

  PixelBuffer decode(SlideDecoder decoder) {
    if (window.width() == 0 || window.height() == 0) {
      return null;
    }
    var decoded = decoder.readWindow(window, request.plane());
    if (!window.equals(decoded.window())) {
      throw new SlideException(DECODE_FAILED, "coverage");
    }
    return checked(decoded.pixels());
  }

  PixelBuffer checked(PixelBuffer pixels) {
    if (pixels == null
        || pixels.width() != window.width()
        || pixels.height() != window.height()
        || !pixels.colorSpace().equals(colorSpace)) {
      throw new SlideException(DECODE_FAILED, "pixels");
    }
    return pixels;
  }

  PixelBuffer sample(PixelBuffer input, RenderOptions color) {
    if (exact() && !color.adjusted()) {
      return input;
    }
    var g = request.grid();
    byte[] data = new byte[g.width() * g.height() * 3];
    int p = 0;
    for (int row = 0; row < g.height(); row++) {
      var v = y.weights(row);
      for (int col = 0; col < g.width(); col++) {
        var u = x.weights(col);
        double red = 0, green = 0, blue = 0, weight = 0;
        for (int j = v.from; j < v.to; j++) {
          for (int i = u.from; i < u.to; i++) {
            double w = u.at(i) * v.at(j);
            int rgb = input.rgb(i, j);
            red += (rgb >> 16) * w;
            green += (rgb >> 8 & 255) * w;
            blue += (rgb & 255) * w;
            weight += w;
          }
        }
        int bg = request.background();
        data[p++] = channel(red, weight, bg >> 16, color);
        data[p++] = channel(green, weight, bg >> 8 & 255, color);
        data[p++] = channel(blue, weight, bg & 255, color);
      }
    }
    return new PixelBuffer(g.width(), g.height(), data, colorSpace);
  }

  private static byte channel(double sum, double weight, int background, RenderOptions o) {
    if (weight == 0) {
      return (byte) background;
    }
    double u = Math.clamp((sum / (255 * weight) - 0.5) * o.contrast() + 0.5 + o.brightness(), 0, 1);
    return (byte) Math.round(255 * Math.pow(u, 1 / o.gamma()) * weight + background * (1 - weight));
  }
}
