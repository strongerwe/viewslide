package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static io.github.strongerwe.viewslide.sqray.SqraySlideProvider.*;

import io.github.strongerwe.viewslide.api.*;
import java.lang.foreign.MemorySegment;
import java.util.*;
import java.util.function.Supplier;

/**
 * 通过同一明场窗口的像素变化核对句柄风格和复位状态。
 *
 * <p>类型：class；源文件：SqrayColor.java</p>
 * <p>创建时间：2026/12/31 23:55</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
final class SqrayColor {
  private static final Map<String, Integer> STYLES = Map.of(REAL, 1, GORGEOUS, 2);
  private final SqrayAccess library;
  private final MemorySegment handle;
  private final Supplier<byte[]> marker;
  private final byte[] raw;
  private final Map<String, byte[]> samples = new HashMap<>();
  private String active;
  private final RenderCapabilities capabilities;

  SqrayColor(SqrayAccess library, MemorySegment handle, Supplier<byte[]> marker) {
    this.library = library;
    this.handle = handle;
    this.marker = marker;
    raw = marker.get();
    for (String style : List.of(REAL, GORGEOUS)) {
      samples.put(style, probe(style));
    }
    // 全白、无校正参数或两种设置输出相同时，不能借此窗口证明开关有效。
    if (Arrays.equals(raw, samples.get(REAL))
        || Arrays.equals(raw, samples.get(GORGEOUS))
        || Arrays.equals(samples.get(REAL), samples.get(GORGEOUS))) {
      capabilities = RenderCapabilities.none();
    } else {
      var rules =
          List.of(
              new RenderRule(
                  RenderStep.NATIVE_STATE,
                  STYLES.keySet(),
                  1,
                  1,
                  false,
                  false,
                  "source-rgb",
                  SqrayLibrary.VERSION + "/state-1"));
      capabilities =
          new RenderCapabilities(Map.of(Operation.TILE, rules, Operation.REGION, rules), true);
    }
  }

  private byte[] probe(String style) {
    // 探测发生在会话交付前，任何异常都会由打开流程回滚并关闭句柄。
    library.correct(handle, true, STYLES.get(style));
    byte[] sample = marker.get();
    library.correct(handle, false, STYLES.get(style));
    if (!baseline()) {
      throw new SlideException(STATE_RESTORE_FAILED, "sqray-probe", "sqray");
    }
    return sample;
  }

  RenderCapabilities capabilities() {
    return capabilities;
  }

  boolean baseline() {
    return active == null && Arrays.equals(raw, marker.get());
  }

  void apply(RenderOptions options) {
    if (capabilities.rules().isEmpty()
        || !STYLES.containsKey(options.style())
        || options.adjusted()
        || options.mode() == RenderMode.SOFTWARE) {
      throw new SlideException(UNSUPPORTED_FEATURE, "sqray-style", "sqray");
    }
    active = options.style();
    library.correct(handle, true, STYLES.get(active));
    if (!Arrays.equals(samples.get(active), marker.get())) {
      throw new SlideException(DECODE_FAILED, "sqray-color-apply", "sqray");
    }
  }

  boolean matches(RenderOptions options) {
    return options.style().equals(active);
  }

  void restore() {
    if (active != null) {
      library.correct(handle, false, STYLES.get(active));
      active = null;
    }
  }
}
