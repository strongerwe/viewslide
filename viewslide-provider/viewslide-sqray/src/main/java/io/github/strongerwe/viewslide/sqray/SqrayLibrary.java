package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static java.lang.foreign.ValueLayout.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.RuntimeContext;
import java.io.*;
import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/**
 * 只为已核实的 Linux ARM64 库集绑定明场只读接口。
 *
 * <p>类型：class；源文件：SqrayLibrary.java</p>
 * <p>创建时间：2026/12/31 22:18</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
final class SqrayLibrary implements SqrayAccess {
  static final String VERSION = "linux-aarch64-f70e14136ed873ce";
  private static final String SERVICE = "libsqrayslideservice.so";
  private final SymbolLookup symbols;
  private final MethodHandle correct;
  private final MethodHandle open,
      close,
      type,
      levels,
      tileSize,
      mpp,
      magnification,
      levelSize,
      padding,
      downsample,
      readTile,
      readRegion;

  static boolean compatible(RuntimeContext context) {
    return context.os().equals("Linux") && context.arch().equals("aarch64");
  }

  static SqrayLibrary load(Path service, boolean experimentalColor) {
    if (!compatible(RuntimeContext.current())) {
      throw unavailable();
    }
    if (!SqrayLibrary.class.getModule().isNativeAccessEnabled()) {
      throw new SlideException(PROVIDER_UNAVAILABLE, "sqray-native-access", "sqray");
    }
    try {
      verifyFiles(service);
      if (experimentalColor) {
        verifyColorFile(service);
      }
      // 依赖以 SONAME 加载，限制搜索路径，避免同名的系统库抢先被选中。
      String search = System.getenv("LD_LIBRARY_PATH");
      if (search == null
          || !service.getParent().equals(Path.of(search))
          || System.getenv("LD_PRELOAD") != null) {
        throw new SlideException(PROVIDER_UNAVAILABLE, "sqray-library-path", "sqray");
      }
      return new SqrayLibrary(
          SymbolLookup.libraryLookup(service, Arena.ofAuto()), experimentalColor);
    } catch (IOException | NoSuchAlgorithmException ex) {
      throw unavailable();
    }
  }

  // 在装入动态库之前核对整套二进制文件，禁止根据函数名猜测未知版本的签名。
  static void verifyFiles(Path service) throws IOException, NoSuchAlgorithmException {
    if (!service.isAbsolute() || !Path.of(SERVICE).equals(service.getFileName())) {
      throw unavailable();
    }
    MessageDigest digest = MessageDigest.getInstance("SHA-256");
    try (var manifest = SqrayLibrary.class.getResourceAsStream("linux-aarch64.sha256")) {
      if (manifest == null) {
        throw unavailable();
      }
      var reader =
          new BufferedReader(
              new InputStreamReader(manifest, java.nio.charset.StandardCharsets.US_ASCII));
      boolean verified = false;
      for (String line; (line = reader.readLine()) != null; ) {
        String filename = line.substring(66);
        verifyDigest(service.resolveSibling(filename), line.substring(0, 64), digest);
        if (filename.equals(SERVICE)) {
          verified = true;
        }
      }
      if (!verified) {
        throw unavailable();
      }
    }
  }

  static void verifyColorFile(Path service) throws IOException, NoSuchAlgorithmException {
    verifyDigest(
        service.resolveSibling("3d.bin"),
        "da83ceb524ca332675d1ac1c423433c24142ffff0456567ee0ffdc4272d9aa29",
        MessageDigest.getInstance("SHA-256"));
  }

  private static void verifyDigest(Path file, String expected, MessageDigest digest)
      throws IOException {
    if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
      throw new SlideException(PROVIDER_UNAVAILABLE, "sqray-missing-dependency", "sqray");
    }
    try (var input = new DigestInputStream(Files.newInputStream(file), digest)) {
      input.transferTo(OutputStream.nullOutputStream());
    }
    if (!HexFormat.of().formatHex(digest.digest()).equals(expected)) {
      throw new SlideException(PROVIDER_UNAVAILABLE, "sqray-digest", "sqray");
    }
  }

  private SqrayLibrary(SymbolLookup symbols, boolean experimentalColor) {
    this.symbols = symbols;
    // 只绑定此版本的三参 C 接口。bool 为一字节，ColorStyle 枚举为 32 位。
    correct =
        experimentalColor
            ? bind("apply_color_correction", null, ADDRESS, JAVA_BOOLEAN, JAVA_INT)
            : null;
    open = bind("open", ADDRESS, ADDRESS, ADDRESS);
    close = bind("close", null, ADDRESS);
    type = bind("get_type", JAVA_INT, ADDRESS);
    levels = bind("get_level_count", JAVA_INT, ADDRESS);
    tileSize = bind("get_tile_size", null, ADDRESS, ADDRESS, ADDRESS);
    mpp = bind("get_mpp", null, ADDRESS, ADDRESS, ADDRESS);
    magnification = bind("get_magnification", null, ADDRESS, ADDRESS);
    levelSize = bind("get_level_size", null, ADDRESS, JAVA_INT, ADDRESS, ADDRESS);
    padding = bind("get_level_right_buttom_bounds_size", null, ADDRESS, JAVA_INT, ADDRESS, ADDRESS);
    downsample = bind("get_level_downsample", JAVA_DOUBLE, ADDRESS, JAVA_INT);
    readTile = bind("read_tile_bgra", JAVA_BOOLEAN, ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT);
    readRegion =
        bind(
            "read_region_bgra",
            JAVA_BOOLEAN,
            ADDRESS,
            ADDRESS,
            JAVA_INT,
            JAVA_INT,
            JAVA_INT,
            JAVA_INT,
            JAVA_INT);
    try {
      if (!(boolean) bind("always_true", JAVA_BOOLEAN).invokeExact()) {
        throw unavailable();
      }
    } catch (Throwable failure) {
      throw error(failure, PROVIDER_UNAVAILABLE, "abi");
    }
  }

  private MethodHandle bind(String name, MemoryLayout result, MemoryLayout... args) {
    var descriptor =
        result == null ? FunctionDescriptor.ofVoid(args) : FunctionDescriptor.of(result, args);
    return Linker.nativeLinker()
        .downcallHandle(
            symbols.find("sqrayslide_" + name).orElseThrow(SqrayLibrary::unavailable), descriptor);
  }

  private static SlideException unavailable() {
    return new SlideException(PROVIDER_UNAVAILABLE, "sqray-abi", "sqray");
  }

  private static SlideException error(Throwable failure, ErrorCode code, String stage) {
    if (failure instanceof Error fatal) {
      throw fatal;
    }
    if (failure instanceof SlideException known) {
      return known;
    }
    return new SlideException(code, stage, "sqray");
  }

  @Override
  public MemorySegment open(Path path) {
    try (var arena = Arena.ofConfined()) {
      var status = arena.allocate(JAVA_INT);
      status.set(JAVA_INT, 0, -1);
      var handle = (MemorySegment) open.invokeExact(arena.allocateFrom(path.toString()), status);
      if (handle.address() == 0 || status.get(JAVA_INT, 0) != 0) {
        var failure = new SlideException(DECODE_FAILED, "sqray-open", "sqray");
        if (handle.address() != 0) {
          try {
            close(handle);
          } catch (SlideException cleanup) {
            failure.addSuppressed(cleanup);
          }
        }
        throw failure;
      }
      return handle;
    } catch (Throwable failure) {
      throw error(failure, DECODE_FAILED, "sqray-open");
    }
  }

  @Override
  public void close(MemorySegment handle) {
    try {
      close.invokeExact(handle);
    } catch (Throwable failure) {
      throw error(failure, CLOSE_FAILED, "sqray-close");
    }
  }

  /**
   * 保存当前句柄的原生块规格和不依赖原生内存的元数据。
   *
   * <p>类型：record；源文件：SqrayLibrary.java</p>
   * <p>创建时间：2026/12/31 22:18</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/31
   */
  record Info(SlideMetadata metadata, int tileWidth, int tileHeight, OptionalDouble mppY) {}

  @Override
  public Info inspect(MemorySegment handle) {
    try (var arena = Arena.ofConfined()) {
      if ((int) type.invokeExact(handle) != 0) {
        throw new SlideException(UNSUPPORTED_FEATURE, "sqray-brightfield", "sqray");
      }
      int count = (int) levels.invokeExact(handle);
      if (count <= 0 || count > 64) {
        throw new SlideException(INVALID_METADATA, "sqray-level-count", "sqray");
      }
      var width = arena.allocate(JAVA_INT);
      var height = arena.allocate(JAVA_INT);
      tileSize.invokeExact(handle, width, height);
      int tw = width.get(JAVA_INT, 0), th = height.get(JAVA_INT, 0);
      if (tw <= 0 || th <= 0) {
        throw new SlideException(INVALID_METADATA, "sqray-tile", "sqray");
      }
      var right = arena.allocate(JAVA_INT);
      var bottom = arena.allocate(JAVA_INT);
      var table = new ArrayList<Level>(count);
      for (int i = 0; i < count; i++) {
        width.fill((byte) 0);
        height.fill((byte) 0);
        right.fill((byte) -1);
        bottom.fill((byte) -1);
        levelSize.invokeExact(handle, i, width, height);
        padding.invokeExact(handle, i, right, bottom);
        double factor = (double) downsample.invokeExact(handle, i);
        if (right.get(JAVA_INT, 0) >= tw || bottom.get(JAVA_INT, 0) >= th) {
          throw new SlideException(INVALID_METADATA, "sqray-padding", "sqray");
        }
        table.add(
            SqrayGeometry.level(
                width.get(JAVA_INT, 0),
                height.get(JAVA_INT, 0),
                right.get(JAVA_INT, 0),
                bottom.get(JAVA_INT, 0),
                factor));
      }
      var x = arena.allocate(JAVA_DOUBLE);
      var y = arena.allocate(JAVA_DOUBLE);
      var objective = arena.allocate(JAVA_FLOAT);
      mpp.invokeExact(handle, x, y);
      magnification.invokeExact(handle, objective);
      var metadata =
          new SlideMetadata(
              "sqray",
              table,
              optional(x.get(JAVA_DOUBLE, 0)),
              optional(objective.get(JAVA_FLOAT, 0)),
              Set.of(),
              "source-rgb");
      return new Info(metadata, tw, th, optional(y.get(JAVA_DOUBLE, 0)));
    } catch (Throwable failure) {
      throw error(failure, INVALID_METADATA, "sqray-metadata");
    }
  }

  @Override
  public void correct(MemorySegment handle, boolean enabled, int style) {
    if (correct == null || (style != 1 && style != 2)) {
      throw new SlideException(UNSUPPORTED_FEATURE, "sqray-color", "sqray");
    }
    try {
      correct.invokeExact(handle, enabled, style);
    } catch (Throwable failure) {
      throw error(
          failure,
          enabled ? DECODE_FAILED : STATE_RESTORE_FAILED,
          enabled ? "sqray-color-apply" : "sqray-color-restore");
    }
  }

  private static OptionalDouble optional(double value) {
    return value > 0 && Double.isFinite(value) ? OptionalDouble.of(value) : OptionalDouble.empty();
  }

  @Override
  public void read(MemorySegment handle, MemorySegment dest, LevelWindow w, Info info) {
    int x = Math.toIntExact(w.x()), y = Math.toIntExact(w.y());
    boolean tile =
        w.width() == info.tileWidth()
            && w.height() == info.tileHeight()
            && x % w.width() == 0
            && y % w.height() == 0;
    try {
      // 瓦片以块编号寻址，区域的原点和尺寸均按当前层像素传入。
      boolean ok =
          tile
              ? (boolean)
                  readTile.invokeExact(handle, dest, x / w.width(), y / w.height(), w.level())
              : (boolean)
                  readRegion.invokeExact(handle, dest, x, y, w.width(), w.height(), w.level());
      if (!ok) {
        throw new SlideException(DECODE_FAILED, tile ? "sqray-tile" : "sqray-region", "sqray");
      }
    } catch (Throwable failure) {
      throw error(failure, DECODE_FAILED, "sqray-read");
    }
  }
}
