package io.github.strongerwe.viewslide.example;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import io.github.strongerwe.viewslide.openslide.OpenSlideProvider;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * 示范通过 OpenSlide 读取同一位置的原图区域和无损 DZI 瓦片。
 *
 * <p>类型：class；源文件：OpenSlideExample.java</p>
 * <p>创建时间：2027/01/01 00:17</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2027/01/01
 */
public final class OpenSlideExample {
  private OpenSlideExample() {}

  public static void main(String[] args) throws IOException {
    String sample = System.getProperty("openslide.sample", "");
    if (sample.isBlank()) {
      throw new IllegalArgumentException("请指定 -Dopenslide.sample");
    }
    var tile = preview(Path.of(sample), Boolean.getBoolean("openslide.experimentalNdpi"));
    System.out.printf(
        "OpenSlide %s PNG %dx%d steps=%s%n",
        tile.summary().libraryVersion(), tile.width(), tile.height(), tile.summary().steps());
  }

  static EncodedImage preview(Path path, boolean experimentalNdpi) throws IOException {
    var builder = SlideEngine.builder();
    if (experimentalNdpi) {
      // 显式注册时禁用服务发现，避免与默认提供者 ID 重复。
      builder.services(null).register(OpenSlideProvider.withExperimentalNdpi());
    }
    try (var engine = builder.build();
        var session = engine.open(SlideSource.file(path), OpenOptions.provider("openslide"))) {
      var info = session.metadata();
      var viewer = DziRenderer.defaults();
      var layout = DziLayout.png(256, 0);
      var desc = viewer.describe(info, layout);
      var address =
          new TileAddress(desc.maxLevel(), info.width() / 2 / 256, info.height() / 2 / 256);
      var roi = session.readRegion(RegionRequest.rgb8(desc.grid(address)));
      var tile = viewer.readTile(session, layout, address, RenderOptions.auto());
      var png = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
      if (png == null || roi.width() != png.getWidth() || roi.height() != png.getHeight()) {
        throw new IllegalStateException("瓦片与区域尺寸不一致");
      }
      for (int y = 0; y < roi.height(); y++) {
        for (int x = 0; x < roi.width(); x++) {
          if (roi.rgb(x, y) != (png.getRGB(x, y) & 0xffffff)) {
            throw new IllegalStateException("瓦片与区域像素不一致");
          }
        }
      }
      return tile;
    }
  }
}
