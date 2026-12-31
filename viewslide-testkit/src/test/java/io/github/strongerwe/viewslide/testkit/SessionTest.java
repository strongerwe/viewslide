package io.github.strongerwe.viewslide.testkit;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * 验证探测冲突、独立打开、按需关联图与关闭后的快照。
 *
 * <p>类型：class；源文件：SessionTest.java</p>
 * <p>创建时间：2026/12/28 15:09</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class SessionTest {
  private final SlideSource source = SyntheticSlides.coordinateGrid(4096, 4096, 1, 4, 16);

  @Test
  void ownership() {
    var plugin = new GridProvider();
    try (var engine = SlideEngine.builder().register(plugin).build()) {
      var info = engine.inspect(source, OpenOptions.defaults());
      assertEquals(4096, info.width());
      assertTrue(info.mpp().isEmpty() && info.objective().isEmpty());
      assertEquals(0, plugin.associatedReads.get());
      assertEquals(1, plugin.closes.get());
      var first = engine.open(source, OpenOptions.defaults());
      try (var second = engine.open(source, OpenOptions.defaults())) {
        assertTrue(first.readAssociated(AssociatedImageId.LABEL).isEmpty());
        var thumb = first.readAssociated(AssociatedImageId.THUMBNAIL).orElseThrow();
        assertEquals(
            Optional.of("grid"),
            first.metadataExtension(new MetadataKey<>("demo.kind", String.class)));
        first.close();
        first.close();
        assertEquals(0xff0000, thumb.rgb(0, 0));
        assertEquals(SESSION_CLOSED, assertThrows(SlideException.class, first::metadata).code());
        assertEquals(4096, second.metadata().height());
      }
      assertEquals(3, plugin.closes.get());
    }
  }

  @Test
  void ambiguity() {
    var one = new GridProvider();
    var two = new GridProvider("demo.second");
    assertEquals(
        DUPLICATE_PROVIDER,
        assertThrows(
                SlideException.class,
                () -> SlideEngine.builder().register(one).register(one).build())
            .code());
    try (var engine = SlideEngine.builder().register(one).register(two).build()) {
      assertEquals(
          AMBIGUOUS_FORMAT,
          assertThrows(SlideException.class, () -> engine.open(source, OpenOptions.defaults()))
              .code());
      assertEquals(
          "demo.second", engine.inspect(source, OpenOptions.provider("demo.second")).providerId());
      two.available = false;
      assertEquals(
          PROVIDER_UNAVAILABLE,
          assertThrows(
                  SlideException.class,
                  () -> engine.open(source, OpenOptions.provider("demo.second")))
              .code());
      assertEquals("demo.reader", engine.inspect(source, OpenOptions.defaults()).providerId());
    }
  }
}
