package io.github.strongerwe.viewslide.example;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import io.github.strongerwe.viewslide.spi.*;
import io.github.strongerwe.viewslide.testkit.*;
import java.io.ByteArrayInputStream;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * 验证独立项目通过已安装构件完成一次公开接口阅片。
 *
 * <p>类型：class；源文件：StandaloneTest.java</p>
 * <p>创建时间：2026/12/28 15:19</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class StandaloneTest {
  @Test
  void read() throws Exception {
    var source = SyntheticSlides.coordinateGrid(4096, 4096, 1, 4, 16);
    try (var engine = SlideEngine.builder().register(SyntheticSlides.provider()).build()) {
      try (var session = engine.open(source, OpenOptions.defaults())) {
        var renderer = DziRenderer.defaults();
        var layout = DziLayout.jpeg(256, 0);
        var metadata = session.metadata();
        assertEquals(4096, metadata.width());
        assertEquals(4096, metadata.height());
        var descriptor = renderer.describe(metadata, layout);
        assertEquals(12, descriptor.maxLevel());
        assertTrue(descriptor.xml().contains("TileSize=\"256\""));
        var roi = session.readRegion(RegionRequest.rgb8(512, 0, 512, 512, 256, 256));
        var address = new TileAddress(11, 1, 0);
        var tile = renderer.readTile(session, layout, address, RenderOptions.auto());
        var image = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
        assertEquals(256, image.getWidth());
        assertEquals(256, image.getHeight());
        assertEquals(0x110200, roi.rgb(20, 40));
        assertEquals(17, image.getRGB(20, 40) >> 16 & 255, 4);
        var gamma =
            renderer.readTile(session, layout, address, RenderOptions.auto().withGamma(1.2));
        assertEquals(List.of(RenderStep.JAVA_PIXEL), gamma.summary().steps());
        assertEquals(1.2, gamma.summary().options().gamma());
        System.out.println(
            "Synthetic GRID 4096x4096 ROI=256x256 JPEG=256x256 gamma=1.2 JAVA_PIXEL");
      }
      assertEquals(0, engine.activeSessions());
    }
  }
}
