package io.github.strongerwe.viewslide.example;

import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.*;
import javax.imageio.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 以独立消费工程生成的合成 TIFF 核对瓦片内容及文件头筛选。
 *
 * <p>类型：class；源文件：OpenSlideExampleTest.java</p>
 * <p>创建时间：2027/01/01 00:17</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2027/01/01
 */
class OpenSlideExampleTest {
  @Test
  void returnsDetachedPngAfterSessionClose(@TempDir Path root) throws Exception {
    var path = root.resolve("synthetic.tif");
    var image = new BufferedImage(259, 259, BufferedImage.TYPE_INT_RGB);
    image.setRGB(129, 131, 0x1234ab);
    var writer = ImageIO.getImageWritersByFormatName("TIFF").next();
    try (var stream = ImageIO.createImageOutputStream(path.toFile())) {
      writer.setOutput(stream);
      var params = writer.getDefaultWriteParam();
      params.setTilingMode(ImageWriteParam.MODE_EXPLICIT);
      params.setTiling(128, 128, 0, 0);
      var metadata = writer.getDefaultStreamMetadata(params);
      var format = metadata.getNativeMetadataFormatName();
      var tree = metadata.getAsTree(format);
      tree.getFirstChild().getAttributes().getNamedItem("value").setNodeValue("LITTLE_ENDIAN");
      metadata.setFromTree(format, tree);
      writer.write(metadata, new IIOImage(image, null, null), params);
    } finally {
      writer.dispose();
    }
    for (boolean trial : new boolean[] {false, true}) {
      var tile = OpenSlideExample.preview(path, trial);
      assertEquals(256, tile.width());
      assertEquals(256, tile.height());
      assertTrue(tile.summary().steps().isEmpty());
      assertEquals("openslide", tile.summary().providerId());
      var png = ImageIO.read(new ByteArrayInputStream(tile.bytes()));
      assertEquals(0x1234ab, png.getRGB(129, 131) & 0xffffff);
    }
  }

  @Test
  void suffixAloneCannotSelectHamamatsu(@TempDir Path root) throws Exception {
    var file = Files.writeString(root.resolve("synthetic.ndpi"), "not a TIFF");
    assertEquals(
        ErrorCode.UNSUPPORTED_FORMAT,
        assertThrows(SlideException.class, () -> OpenSlideExample.preview(file, true)).code());
  }
}
