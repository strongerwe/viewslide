package io.github.strongerwe.viewslide.dzi;

import io.github.strongerwe.viewslide.api.*;

/**
 * 通过共用布局和核心渲染桥生成描述、瓦片及展示区域。
 *
 * <p>类型：class；源文件：DziRenderer.java</p>
 * <p>创建时间：2026/12/28 15:19</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class DziRenderer {
  private final ImageCodec codec;

  public DziRenderer(ImageCodec codec) {
    this.codec = java.util.Objects.requireNonNull(codec);
  }

  public static DziRenderer defaults() {
    return new DziRenderer(new ImageIoCodec());
  }

  public DziDescriptor describe(SlideMetadata metadata, DziLayout layout) {
    if (layout.scene() != 0 || !layout.plane().equals(PlaneSelection.DEFAULT)) {
      throw new SlideException(ErrorCode.UNSUPPORTED_FEATURE, "layout");
    }
    return new DziDescriptor(metadata.width(), metadata.height(), layout);
  }

  public EncodedImage readTile(
      SlideSession session, DziLayout layout, TileAddress address, RenderOptions options) {
    var grid = describe(session.metadata(), layout).grid(address);
    var target =
        new TileTarget(
            address.z(),
            address.column(),
            address.row(),
            layout.tileSize(),
            layout.overlap(),
            layout.format(),
            layout.quality());
    var result =
        RenderBridge.render(
            session, new RenderRequest(RegionRequest.rgb8(grid), target, options), codec);
    return new EncodedImage(
        layout.format(), grid.width(), grid.height(), result.encoded(), result.summary());
  }

  public RenderedRegion renderRegion(
      SlideSession session, RegionRequest region, RenderOptions options) {
    var result = RenderBridge.render(session, new RenderRequest(region, null, options), codec);
    return new RenderedRegion(result.pixels(), result.summary());
  }
}
