package io.github.strongerwe.viewslide.sqray;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import io.github.strongerwe.viewslide.testkit.SyntheticSlides;
import java.nio.*;
import java.nio.file.*;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 验证通过服务注册发现插件，并在加载动态库前区分缺件和错误格式。
 *
 * <p>类型：class；源文件：SqrayProviderTest.java</p>
 * <p>创建时间：2026/12/31 22:12</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
class SqrayProviderTest {
  @Test
  void rejectsUnknownLibraryBeforeBinding(@TempDir Path root) throws Exception {
    var library = root.resolve("libsqrayslideservice.so");
    assertEquals(
        "sqray-missing-dependency",
        assertThrows(SlideException.class, () -> SqrayLibrary.verifyFiles(library)).stage());
    Files.writeString(library, "unrecognized binary");
    assertEquals(
        "sqray-digest",
        assertThrows(SlideException.class, () -> SqrayLibrary.verifyFiles(library)).stage());
    assertEquals(
        PROVIDER_UNAVAILABLE,
        assertThrows(SlideException.class, () -> SqrayLibrary.verifyFiles(library.getFileName()))
            .code());
  }

  @Test
  void failedSqrayLoadDoesNotBlockAnotherProvider(@TempDir Path root) throws Exception {
    String original = System.getProperty("sqray.library");
    var file = root.resolve("sample.sdpc");
    var bytes = ByteBuffer.allocate(58).order(ByteOrder.LITTLE_ENDIAN);
    bytes.put((byte) 'S').put((byte) 'Q').position(42);
    bytes.putInt(4096).putInt(2048).putInt(512).putInt(512);
    Files.write(file, bytes.array());
    var grid = SyntheticSlides.provider();
    System.setProperty("sqray.library", root.resolve("libsqrayslideservice.so").toString());
    try (var engine = SlideEngine.builder().register(grid).build()) {
      assertEquals(
          PROVIDER_UNAVAILABLE,
          assertThrows(
                  SlideException.class,
                  () -> engine.inspect(SlideSource.file(file), OpenOptions.defaults()))
              .code());
      assertEquals(
          64,
          engine
              .inspect(SyntheticSlides.coordinateGrid(64, 64, 1), OpenOptions.defaults())
              .width());
      assertEquals(1, grid.closes.get());
    } finally {
      if (original == null) {
        System.clearProperty("sqray.library");
      } else {
        System.setProperty("sqray.library", original);
      }
    }
  }

  @Test
  void discoversSdpcWithoutLibrary(@TempDir Path root) throws Exception {
    var provider =
        ServiceLoader.load(SlideProvider.class).stream()
            .map(ServiceLoader.Provider::get)
            .filter(p -> p.descriptor().providerId().equals("sqray"))
            .findFirst()
            .orElseThrow();
    var file = root.resolve("mislabeled.data");
    var bytes = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN);
    bytes.put((byte) 'S').put((byte) 'Q').position(42);
    bytes.putInt(4096).putInt(2048).putInt(512).putInt(512);
    Files.write(file, bytes.array());
    var source = new ResolvedSource(SlideSource.Layout.FILE, root, file.getFileName(), null);
    assertTrue(provider.probe(new ProbeInput(source)).score() > 0);
    bytes.put(2, (byte) 'L');
    Files.write(file, bytes.array());
    assertEquals(ProbeResult.NONE, provider.probe(new ProbeInput(source)));
    assertFalse(provider.availability(new RuntimeContext("Mac OS X", "aarch64")).available());
    try (var engine = SlideEngine.builder().build()) {
      Files.write(file, new byte[] {'S', 'Q'});
      assertEquals(
          INCOMPLETE_SOURCE,
          assertThrows(
                  SlideException.class,
                  () -> engine.inspect(SlideSource.file(file), OpenOptions.defaults()))
              .code());
      Files.write(file, new byte[] {1, 2, 3});
      assertEquals(
          UNSUPPORTED_FORMAT,
          assertThrows(
                  SlideException.class,
                  () -> engine.inspect(SlideSource.file(file), OpenOptions.defaults()))
              .code());
    }
  }
}
