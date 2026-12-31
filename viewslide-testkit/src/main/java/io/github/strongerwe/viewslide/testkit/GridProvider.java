package io.github.strongerwe.viewslide.testkit;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 提供可观测窗口、加载和关闭次数的合成插件。
 *
 * <p>类型：class；源文件：GridProvider.java</p>
 * <p>创建时间：2026/12/28 15:15</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public class GridProvider implements SlideProvider {
  public final AtomicInteger loads = new AtomicInteger(),
      opens = new AtomicInteger(),
      reads = new AtomicInteger(),
      closes = new AtomicInteger(),
      associatedReads = new AtomicInteger();
  public volatile LevelWindow last;
  public volatile boolean available = true;
  private final String id;

  public GridProvider() {
    this("demo.reader");
  }

  public GridProvider(String id) {
    this.id = id;
  }

  @Override
  public ProviderDescriptor descriptor() {
    return new ProviderDescriptor(
        id, "1", 1, Set.of("GRID"), Set.of(SlideSource.Layout.MEMORY), Set.of("associated"), 0);
  }

  @Override
  public ProbeResult probe(ProbeInput input) {
    var header = input.header(4);
    return header.length == 4 && ByteBuffer.wrap(header).getInt() == SyntheticSlides.MAGIC
        ? new ProbeResult(100, true)
        : ProbeResult.NONE;
  }

  @Override
  public Availability availability(RuntimeContext context) {
    loads.incrementAndGet();
    return new Availability(available, "synthetic-1");
  }

  @Override
  public SlideDecoder open(ResolvedSource source, OpenOptions options) {
    var data = ByteBuffer.wrap(source.header(276));
    data.getInt();
    long w = data.getLong(), h = data.getLong();
    var levels = new ArrayList<Level>();
    while (data.hasRemaining()) {
      int scale = data.getInt();
      if (scale <= 0) {
        throw new SlideException(ErrorCode.INVALID_METADATA, "grid");
      }
      levels.add(new Level(Math.ceilDiv(w, scale), Math.ceilDiv(h, scale), scale, scale));
    }
    opens.incrementAndGet();
    return decoder(levels);
  }

  protected SlideDecoder decoder(List<Level> levels) {
    return new GridDecoder(levels);
  }

  protected int rgb(long x, long y) {
    return CoordinateGrid.rgb(x, y);
  }

  protected void beforeRead(LevelWindow window) {}

  /**
   * 按窗口即时生成位置标记并提供按需缩略图。
   *
   * <p>类型：class；源文件：GridProvider.java</p>
   * <p>创建时间：2026/12/28 15:15</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  public class GridDecoder implements SlideDecoder, AssociatedImageAccess {
    private final List<Level> levels;

    public GridDecoder(List<Level> levels) {
      this.levels = List.copyOf(levels);
    }

    @Override
    public SlideMetadata metadata() {
      return new SlideMetadata(
          id,
          levels,
          OptionalDouble.empty(),
          OptionalDouble.empty(),
          Set.of(AssociatedImageId.THUMBNAIL),
          "sRGB");
    }

    @Override
    public SlideCapabilities capabilities() {
      return new SlideCapabilities(true, false, RenderCapabilities.none());
    }

    @Override
    public List<MetadataExtension<?>> extensions() {
      return List.of(
          new MetadataExtension<String>() {
            @Override
            public MetadataKey<String> key() {
              return new MetadataKey<>("demo.kind", String.class);
            }

            @Override
            public String snapshot() {
              return "grid";
            }
          });
    }

    @Override
    public Optional<PixelBuffer> readAssociated(AssociatedImageId image) {
      if (!image.equals(AssociatedImageId.THUMBNAIL)) {
        return Optional.empty();
      }
      associatedReads.incrementAndGet();
      return Optional.of(new PixelBuffer(1, 1, new byte[] {-1, 0, 0}));
    }

    @Override
    public DecodedWindow readWindow(LevelWindow window, PlaneSelection plane) {
      beforeRead(window);
      last = window;
      reads.incrementAndGet();
      int scale = (int) levels.get(window.level()).scaleX();
      byte[] data = new byte[window.width() * window.height() * 3];
      int p = 0;
      for (int y = 0; y < window.height(); y++) {
        for (int x = 0; x < window.width(); x++) {
          int color = rgb((window.x() + x) * scale, (window.y() + y) * scale);
          data[p++] = (byte) (color >> 16);
          data[p++] = (byte) (color >> 8);
          data[p++] = (byte) color;
        }
      }
      return new DecodedWindow(window, new PixelBuffer(window.width(), window.height(), data));
    }

    @Override
    public void close() {
      closes.incrementAndGet();
    }
  }
}
