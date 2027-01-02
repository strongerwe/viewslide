package io.github.strongerwe.viewslide.openslide;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.openslide.OpenSlide;

/**
 * 按需加载 OpenSlide 并将分块 TIFF 或 Aperio 窗口转换为 RGB8。
 *
 * <p>类型：class；源文件：OpenSlideProvider.java</p>
 * <p>创建时间：2026/12/28 15:26</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class OpenSlideProvider implements SlideProvider {
  public static final MetadataKey<String> VENDOR =
      new MetadataKey<>("openslide.vendor", String.class);
  private static final AtomicInteger ACTIVE = new AtomicInteger();

  private final Set<String> vendors;

  public OpenSlideProvider() {
    this(Set.of("aperio", "generic-tiff"));
  }

  private OpenSlideProvider(Set<String> vendors) {
    this.vendors = vendors;
  }

  /** 显式允许试读通过 TIFF 结构探测且被当前 OpenSlide 识别为 Hamamatsu 的输入。 */
  public static OpenSlideProvider withExperimentalNdpi() {
    return new OpenSlideProvider(Set.of("aperio", "generic-tiff", "hamamatsu"));
  }

  static int active() {
    return ACTIVE.get();
  }

  @Override
  public ProviderDescriptor descriptor() {
    return new ProviderDescriptor(
        "openslide", "1", 1, vendors, Set.of(SlideSource.Layout.FILE), Set.of("associated"), 0);
  }

  @Override
  public ProbeResult probe(ProbeInput input) {
    byte[] bytes = input.header(4);
    if (bytes.length != 4) {
      return ProbeResult.NONE;
    }
    boolean le =
        bytes[0] == 'I' && bytes[1] == 'I' && (bytes[2] == 42 || bytes[2] == 43) && bytes[3] == 0;
    boolean be =
        bytes[0] == 'M' && bytes[1] == 'M' && bytes[2] == 0 && (bytes[3] == 42 || bytes[3] == 43);
    return le || be ? new ProbeResult(10, true) : ProbeResult.NONE;
  }

  @Override
  public Availability availability(RuntimeContext context) {
    try {
      String path = System.getProperty("openslide.library");
      if (path != null) {
        System.load(path);
      }
      return new Availability(true, OpenSlide.getLibraryVersion());
    } catch (LinkageError | RuntimeException error) {
      return new Availability(false, "unknown");
    }
  }

  @Override
  public SlideDecoder open(ResolvedSource source, OpenOptions options) {
    var file = source.entry().toFile();
    String vendor = OpenSlide.detectVendor(file);
    if (vendor == null || !vendors.contains(vendor)) {
      throw new SlideException(UNSUPPORTED_FORMAT, "vendor", "openslide");
    }
    try {
      return new Decoder(new OpenSlide(file), vendor);
    } catch (IOException ex) {
      throw new SlideException(DECODE_FAILED, "open", "openslide");
    }
  }

  /**
   * 将原生层像素位置换算成 OpenSlide 所需的原图起点。
   *
   * <p>类型：class；源文件：OpenSlideProvider.java</p>
   * <p>创建时间：2026/12/28 15:26</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  private static final class Decoder implements SlideDecoder, AssociatedImageAccess {
    final OpenSlide slide;
    final String vendor;

    Decoder(OpenSlide slide, String vendor) {
      this.slide = slide;
      this.vendor = vendor;
      ACTIVE.incrementAndGet();
    }

    private OptionalDouble property(String name) {
      String value = slide.getProperties().get(name);
      return value == null ? OptionalDouble.empty() : OptionalDouble.of(Double.parseDouble(value));
    }

    @Override
    public SlideMetadata metadata() {
      var levels = new ArrayList<Level>();
      for (int i = 0; i < slide.getLevelCount(); i++) {
        double scale = slide.getLevelDownsample(i);
        levels.add(new Level(slide.getLevelWidth(i), slide.getLevelHeight(i), scale, scale));
      }
      var images = new HashSet<AssociatedImageId>();
      slide.getAssociatedImages().keySet().forEach(key -> images.add(new AssociatedImageId(key)));
      return new SlideMetadata(
          "openslide",
          levels,
          property(OpenSlide.PROPERTY_NAME_MPP_X),
          property(OpenSlide.PROPERTY_NAME_OBJECTIVE_POWER),
          images,
          "source-rgb");
    }

    @Override
    public List<MetadataExtension<?>> extensions() {
      return List.of(
          new MetadataExtension<String>() {
            @Override
            public MetadataKey<String> key() {
              return VENDOR;
            }

            @Override
            public String snapshot() {
              return vendor;
            }
          });
    }

    @Override
    public SlideCapabilities capabilities() {
      return new SlideCapabilities(true, false, RenderCapabilities.none());
    }

    @Override
    public Optional<PixelBuffer> readAssociated(AssociatedImageId id) {
      var image = slide.getAssociatedImages().get(id.value());
      if (image == null) {
        return Optional.empty();
      }
      try {
        return Optional.of(rgb(image.toBufferedImage()));
      } catch (IOException e) {
        throw new SlideException(DECODE_FAILED, "associated", "openslide");
      }
    }

    private static PixelBuffer rgb(java.awt.image.BufferedImage image) {
      int w = image.getWidth(), h = image.getHeight();
      byte[] data = new byte[Math.multiplyExact(Math.multiplyExact(w, h), 3)];
      // OpenSlide Java 0.13.0 的区域和关联图都是预乘 ARGB。直接取通道，
      // 避免 getRGB() 按内嵌 ICC 转至 sRGB 后仍被标记为 source-rgb。
      var raster = image.getRaster();
      int[] rgba = new int[4];
      int p = 0;
      for (int y = 0; y < h; y++) {
        for (int x = 0; x < w; x++) {
          raster.getPixel(x, y, rgba);
          int white = 255 - rgba[3];
          for (int channel = 0; channel < 3; channel++) {
            data[p++] = (byte) (rgba[channel] + white);
          }
        }
      }
      return new PixelBuffer(w, h, data, "source-rgb");
    }

    private long origin(long pixel, int level) {
      try {
        return java.math.BigDecimal.valueOf(slide.getLevelDownsample(level))
            .multiply(java.math.BigDecimal.valueOf(pixel))
            .setScale(0, java.math.RoundingMode.FLOOR)
            .longValueExact();
      } catch (ArithmeticException ex) {
        throw new SlideException(UNSUPPORTED_FEATURE, "origin", "openslide");
      }
    }

    @Override
    public DecodedWindow readWindow(LevelWindow w, PlaneSelection plane) {
      long x = origin(w.x(), w.level()), y = origin(w.y(), w.level());
      try {
        return new DecodedWindow(w, rgb(slide.readRegion(x, y, w.level(), w.width(), w.height())));
      } catch (IOException e) {
        throw new SlideException(DECODE_FAILED, "window", "openslide");
      }
    }

    @Override
    public void close() {
      slide.close();
      ACTIVE.decrementAndGet();
    }
  }
}
