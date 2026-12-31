package io.github.strongerwe.viewslide.example;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.sqray.SqraySlideProvider;
import io.github.strongerwe.viewslide.testkit.SyntheticSlides;
import org.junit.jupiter.api.Test;

/**
 * 用合成图验证示例的无调色读取和不支持风格时的错误处理。
 *
 * <p>类型：class；源文件：SqrayExampleTest.java</p>
 * <p>创建时间：2026/12/31 23:58</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
class SqrayExampleTest {
  @Test
  void previewAndRejectUnavailableStyles() {
    try (var engine =
        SlideEngine.builder().services(null).register(SyntheticSlides.provider()).build()) {
      try (var session =
          engine.open(SyntheticSlides.coordinateGrid(512, 512, 1), OpenOptions.defaults())) {
        var result = SqrayExample.preview(session, "");
        assertEquals(256, result.width());
        assertEquals(256, result.height());
        assertTrue(result.summary().steps().isEmpty());
        for (String style :
            java.util.List.of(SqraySlideProvider.REAL, SqraySlideProvider.GORGEOUS)) {
          assertEquals(
              UNSUPPORTED_FEATURE,
              assertThrows(SlideException.class, () -> SqrayExample.preview(session, style))
                  .code());
        }
      }
      assertEquals(0, engine.activeSessions());
    }
  }

  @Test
  void rejectMistypedStylesBeforeLoading() {
    assertThrows(IllegalArgumentException.class, () -> SqrayExample.options("unknown"));
    var options = SqrayExample.options(SqraySlideProvider.REAL);
    assertEquals(RenderMode.NATIVE, options.mode());
    assertEquals("sqray.real", options.style());
    assertFalse(options.adjusted());
  }
}
