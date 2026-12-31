package io.github.strongerwe.viewslide.example;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import io.github.strongerwe.viewslide.sqray.SqraySlideProvider;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * 示范以同一风格读取明场 SDPC 的展示区域与无损瓦片，并复核原图。
 *
 * <p>类型：class；源文件：SqrayExample.java</p>
 * <p>创建时间：2026/12/31 23:59</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
public final class SqrayExample {
  private SqrayExample() {}

  public static void main(String[] args) {
    String style = System.getProperty("sqray.style", "");
    options(style);
    String sample = System.getProperty("sqray.sample", "");
    if (sample.isBlank()) {
      throw new IllegalArgumentException("请指定 -Dsqray.sample");
    }
    var provider =
        style.isEmpty() ? new SqraySlideProvider() : SqraySlideProvider.withExperimentalColor();
    try (var engine = SlideEngine.builder().services(null).register(provider).build();
        var session =
            engine.open(SlideSource.file(Path.of(sample)), OpenOptions.provider("sqray"))) {
      var tile = preview(session, style);
      System.out.printf(
          "PNG %dx%d steps=%s cacheHit=%s%n",
          tile.width(), tile.height(), tile.summary().steps(), tile.summary().cacheHit());
    }
  }

  static RenderOptions options(String style) {
    return switch (style) {
      case "" -> RenderOptions.auto();
      case SqraySlideProvider.REAL, SqraySlideProvider.GORGEOUS ->
          RenderOptions.auto().withMode(RenderMode.NATIVE).withStyle(style);
      default -> throw new IllegalArgumentException("未知 Sqray 风格");
    };
  }

  static EncodedImage preview(SlideSession session, String style) {
    var options = options(style);
    var viewer = DziRenderer.defaults();
    var layout = DziLayout.png(256, 0);
    var descriptor = viewer.describe(session.metadata(), layout);
    var address = new TileAddress(descriptor.maxLevel(), 0, 0);
    var region = RegionRequest.rgb8(descriptor.grid(address));
    var original = session.readRegion(region);
    var tile = viewer.readTile(session, layout, address, options);
    var displayed = viewer.renderRegion(session, region, options);
    if (!tile.summary().steps().equals(displayed.summary().steps())
        || !Arrays.equals(original.bytes(), session.readRegion(region).bytes())) {
      throw new IllegalStateException("展示步骤或复读原图不一致");
    }
    return tile;
  }
}
