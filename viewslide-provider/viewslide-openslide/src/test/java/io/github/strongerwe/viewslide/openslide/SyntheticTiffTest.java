package io.github.strongerwe.viewslide.openslide;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.*;
import javax.imageio.*;
import javax.imageio.plugins.tiff.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 在本地生成分块 TIFF 检验真实绑定的坐标转换和句柄关闭。
 *
 * <p>类型：class；源文件：SyntheticTiffTest.java</p>
 * <p>创建时间：2026/12/28 15:26</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class SyntheticTiffTest {
  @Test
  void tiled(@TempDir Path directory) throws Exception {
    var path = grid(directory, false);
    try (var engine = SlideEngine.builder().build();
        var s = engine.open(SlideSource.file(path), OpenOptions.defaults())) {
      assertEquals(513, s.metadata().width());
      assertEquals(257, s.metadata().height());
      assertEquals(0x8844cc, s.readRegion(RegionRequest.rgb8(256, 22, 3, 3, 3, 3)).rgb(1, 1));
      assertEquals(0xffff00, s.readRegion(RegionRequest.rgb8(512, 256, 1, 1, 1, 1)).rgb(0, 0));
      assertTrue(s.readAssociated(AssociatedImageId.THUMBNAIL).isEmpty());
      assertEquals(1, OpenSlideProvider.active());
    }
    assertEquals(0, OpenSlideProvider.active());
  }

  @Test
  void sourceRgbRetainsStoredChannelsWithEmbeddedProfile(@TempDir Path directory) throws Exception {
    var path = grid(directory, true);
    try (var engine = SlideEngine.builder().build();
        var s = engine.open(SlideSource.file(path), OpenOptions.defaults());
        var direct = new org.openslide.OpenSlide(path.toFile())) {
      assertFalse(direct.getColorModel().getColorSpace().isCS_sRGB());
      var pixels = s.readRegion(RegionRequest.rgb8(257, 23, 1, 1, 1, 1));
      assertEquals("source-rgb", pixels.colorSpace());
      assertEquals(0x8844cc, pixels.rgb(0, 0));
    }
  }

  private static Path grid(Path directory, boolean linearRgb) throws Exception {
    var path = directory.resolve("grid.tif");
    var image = new BufferedImage(513, 257, BufferedImage.TYPE_INT_RGB);
    image.setRGB(257, 23, 0x8844cc);
    image.setRGB(512, 256, 0xffff00);
    var writer = ImageIO.getImageWritersByFormatName("TIFF").next();
    try (var output = ImageIO.createImageOutputStream(path.toFile())) {
      writer.setOutput(output);
      var params = writer.getDefaultWriteParam();
      params.setTilingMode(ImageWriteParam.MODE_EXPLICIT);
      params.setTiling(128, 128, 0, 0);
      var stream = writer.getDefaultStreamMetadata(params);
      var name = stream.getNativeMetadataFormatName();
      var tree = stream.getAsTree(name);
      tree.getFirstChild().getAttributes().getNamedItem("value").setNodeValue("LITTLE_ENDIAN");
      stream.setFromTree(name, tree);
      var metadata =
          writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image), params);
      if (linearRgb) {
        // 只附加线性 RGB 标记，已知像素的存储值保持不变。
        var tags = TIFFDirectory.createFromMetadata(metadata);
        var icc = BaselineTIFFTagSet.getInstance().getTag(BaselineTIFFTagSet.TAG_ICC_PROFILE);
        byte[] profile = ICC_Profile.getInstance(ColorSpace.CS_LINEAR_RGB).getData();
        tags.addTIFFField(new TIFFField(icc, TIFFTag.TIFF_UNDEFINED, profile.length, profile));
        metadata = tags.getAsMetadata();
      }
      writer.write(stream, new IIOImage(image, null, metadata), params);
    } finally {
      writer.dispose();
    }

    return path;
  }
}
