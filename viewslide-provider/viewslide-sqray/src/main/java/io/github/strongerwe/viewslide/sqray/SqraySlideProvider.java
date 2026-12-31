package io.github.strongerwe.viewslide.sqray;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.Set;

/**
 * 按结构探测明场 SDPC 并延迟加载已核实的 Sqray 绑定。
 *
 * <p>类型：class；源文件：SqraySlideProvider.java</p>
 * <p>创建时间：2026/12/31 22:17</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
public final class SqraySlideProvider implements SlideProvider {
  public static final MetadataKey<Double> MPP_Y = new MetadataKey<>("sqray.mpp-y", Double.class);
  public static final MetadataKey<Integer> TILE_WIDTH =
      new MetadataKey<>("sqray.tile-width", Integer.class);
  public static final MetadataKey<Integer> TILE_HEIGHT =
      new MetadataKey<>("sqray.tile-height", Integer.class);
  public static final String REAL = "sqray.real";
  public static final String GORGEOUS = "sqray.gorgeous";

  private final boolean experimentalColor;
  private volatile SqrayLibrary library;

  public SqraySlideProvider() {
    this(false);
  }

  private SqraySlideProvider(boolean experimentalColor) {
    this.experimentalColor = experimentalColor;
  }

  /** 显式启用当前库版本的明场句柄风格试验，每次打开均核对标记窗口。 */
  public static SqraySlideProvider withExperimentalColor() {
    return new SqraySlideProvider(true);
  }

  @Override
  public ProviderDescriptor descriptor() {
    return new ProviderDescriptor(
        "sqray", "1", 1, Set.of("sdpc"), Set.of(SlideSource.Layout.FILE), Set.of(), 0);
  }

  @Override
  public ProbeResult probe(ProbeInput input) {
    byte[] bytes = input.header(58);
    if (bytes.length < 2 || bytes[0] != 'S' || bytes[1] != 'Q') {
      return ProbeResult.NONE;
    }
    if (bytes.length >= 4 && (bytes[2] != 0 || bytes[3] != 0)) {
      return ProbeResult.NONE;
    }
    if (bytes.length < 58) {
      return new ProbeResult(90, false);
    }
    var fields = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    // 只用文件头宽高与瓦片宽高筛选候选，实际格式由配套库确认。
    for (int off = 42; off < 58; off += 4) {
      if (fields.getInt(off) <= 0) {
        return ProbeResult.NONE;
      }
    }
    return new ProbeResult(90, true);
  }

  @Override
  public synchronized Availability availability(RuntimeContext context) {
    if (!SqrayLibrary.compatible(context)) {
      return new Availability(false, "unsupported-platform");
    }
    if (library == null) {
      String configured = System.getProperty("sqray.library", "");
      if (configured.isBlank()) {
        return new Availability(false, "missing-library");
      }
      try {
        library = SqrayLibrary.load(Path.of(configured), experimentalColor);
      } catch (SlideException ex) {
        return new Availability(false, ex.stage());
      } catch (RuntimeException | LinkageError ex) {
        return new Availability(false, "unverified-library");
      }
    }
    return new Availability(true, SqrayLibrary.VERSION);
  }

  @Override
  public SlideDecoder open(ResolvedSource source, OpenOptions options) {
    if (library == null && !availability(RuntimeContext.current()).available()) {
      throw new SlideException(ErrorCode.PROVIDER_UNAVAILABLE, "load", "sqray");
    }
    return new SqrayDecoder(library, source.entry(), experimentalColor);
  }
}
