package io.github.strongerwe.viewslide.testkit;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 通过独立的最小插件和合成插件验证服务发现、输入授权及快照。
 *
 * <p>类型：class；源文件：ProviderContractTest.java</p>
 * <p>创建时间：2026/12/28 15:16</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class ProviderContractTest {
  @TempDir Path temp;

  /**
   * 仅实现必要方法的测试提供者，支持内存和文件输入。
   *
   * <p>类型：class；源文件：ProviderContractTest.java</p>
   * <p>创建时间：2026/12/28 15:16</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  static class Minimal implements SlideProvider {
    int closes, loads, major = 1;
    boolean invalid, failClose;

    @Override
    public ProviderDescriptor descriptor() {
      return new ProviderDescriptor(
          "minimal", "1", major, Set.of("GRID"), Set.of(SlideSource.Layout.values()), Set.of(), 0);
    }

    @Override
    public ProbeResult probe(ProbeInput input) {
      var layout = input.layout();
      byte[] bytes =
          layout == SlideSource.Layout.DIRECTORY ? input.read("entry.unknown", 4) : input.header(4);
      if (!Arrays.equals(bytes, new byte[] {71, 82, 73, 68})) {
        return ProbeResult.NONE;
      }
      if (layout == SlideSource.Layout.FILE_SET || layout == SlideSource.Layout.DIRECTORY) {
        return new ProbeResult(100, input.read("data/part", 1).length == 1);
      }
      return new ProbeResult(100, true);
    }

    @Override
    public Availability availability(RuntimeContext ctx) {
      loads++;
      return new Availability(true, "1");
    }

    @Override
    public SlideDecoder open(ResolvedSource source, OpenOptions options) {
      return new SlideDecoder() {
        @Override
        public SlideMetadata metadata() {
          return new SlideMetadata(
              "minimal",
              List.of(new Level(invalid ? 0 : 32, 32, 1, 1)),
              OptionalDouble.empty(),
              OptionalDouble.empty(),
              Set.of(),
              "sRGB");
        }

        @Override
        public SlideCapabilities capabilities() {
          return SlideCapabilities.basic();
        }

        @Override
        public DecodedWindow readWindow(LevelWindow window, PlaneSelection plane) {
          byte[] data = new byte[window.width() * window.height() * 3];
          Arrays.fill(data, (byte) 255);
          return new DecodedWindow(window, new PixelBuffer(window.width(), window.height(), data));
        }

        @Override
        public void close() {
          closes++;
          if (failClose) {
            throw new IllegalStateException();
          }
        }
      };
    }
  }

  @Test
  void servicesAndSpi() throws Exception {
    var service = temp.resolve("META-INF/services/" + SlideProvider.class.getName());
    Files.createDirectories(service.getParent());
    Files.writeString(service, GridProvider.class.getName());
    var grid = new GridProvider();
    var plugin = new Minimal();
    plugin.major = 2;
    try (var loader =
        new URLClassLoader(
            new java.net.URL[] {temp.toUri().toURL()}, getClass().getClassLoader())) {
      assertEquals(
          DUPLICATE_PROVIDER,
          assertThrows(
                  SlideException.class,
                  () -> SlideEngine.builder().services(loader).register(grid).build())
              .code());
      assertEquals(
          INCOMPATIBLE_SPI,
          assertThrows(SlideException.class, () -> SlideEngine.builder().register(plugin).build())
              .code());
      assertEquals(0, grid.loads.get() + plugin.loads);
    }
  }

  @Test
  void sameWindow() {
    var plugin = new Minimal();
    var grid = new GridProvider();
    var source = SyntheticSlides.coordinateGrid(32, 32, 1);
    try (var engine = SlideEngine.builder().register(plugin).register(grid).build()) {
      var a = engine.open(source, OpenOptions.provider("minimal"));
      var b = engine.open(source, OpenOptions.provider("demo.reader"));
      var request = RegionRequest.rgb8(0, 0, 8, 8, 8, 8);
      var raw = a.readRegion(request);
      assertFalse(a.capabilities().associated());
      assertTrue(b.capabilities().associated());
      assertEquals(
          UNSUPPORTED_FEATURE,
          assertThrows(SlideException.class, () -> a.readAssociated(AssociatedImageId.LABEL))
              .code());
      assertTrue(a.metadataExtension(new MetadataKey<>("demo.kind", String.class)).isEmpty());
      var compare = b.readRegion(request);
      a.close();
      b.close();
      assertArrayEquals(raw.bytes(), compare.bytes());
      assertEquals(1, plugin.closes);
      assertEquals(1, grid.closes.get());
    }
  }

  @Test
  void rollback() {
    var plugin = new Minimal();
    plugin.invalid = true;
    plugin.failClose = true;
    try (var engine = SlideEngine.builder().register(plugin).build()) {
      var error =
          assertThrows(
              SlideException.class,
              () ->
                  engine.inspect(
                      SyntheticSlides.coordinateGrid(32, 32, 1), OpenOptions.defaults()));
      assertEquals(INVALID_METADATA, error.code());
      assertEquals(CLOSE_FAILED, ((SlideException) error.getSuppressed()[0]).code());
      assertEquals(0, engine.activeSessions());
      assertEquals(1, plugin.closes);
    }
  }

  @Test
  void members() throws Exception {
    var root = Files.createDirectory(temp.resolve("root"));
    var entry = Files.writeString(root.resolve("entry.unknown"), "GRID");
    var part = Files.writeString(Files.createDirectory(root.resolve("data")).resolve("part"), "a");
    var set = SlideSource.fileSet(root, entry.getFileName());
    var plugin = new Minimal();
    try (var engine = SlideEngine.builder().register(plugin).build()) {
      for (var input : List.of(set, SlideSource.directory(root), SlideSource.file(entry))) {
        assertEquals(32, engine.inspect(input, OpenOptions.defaults()).width());
      }
      Files.delete(part);
      assertEquals(
          INCOMPLETE_SOURCE,
          assertThrows(SlideException.class, () -> engine.inspect(set, OpenOptions.defaults()))
              .code());
      var external = Files.writeString(temp.resolve("external"), "x");
      Files.createSymbolicLink(part, external);
      assertEquals(
          INCOMPLETE_SOURCE,
          assertThrows(SlideException.class, () -> engine.inspect(set, OpenOptions.defaults()))
              .code());
      assertEquals(
          INCOMPLETE_SOURCE,
          assertThrows(
                  SlideException.class,
                  () ->
                      engine.inspect(
                          SlideSource.fileSet(root, Path.of("../external")),
                          OpenOptions.defaults()))
              .code());
      assertEquals(
          RESOURCE_LIMIT,
          assertThrows(
                  SlideException.class,
                  () ->
                      new ProbeInput(
                              new ResolvedSource(
                                  SlideSource.Layout.FILE, root, entry.getFileName(), null))
                          .header(65537))
              .code());
      assertEquals(3, plugin.closes);
    }
  }
}
