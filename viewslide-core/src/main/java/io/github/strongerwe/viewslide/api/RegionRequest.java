package io.github.strongerwe.viewslide.api;

/**
 * 定义明场 RGB8 区域请求的场景、采样和补边规则。
 *
 * <p>类型：record；源文件：RegionRequest.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RegionRequest(
    int scene,
    PlaneSelection plane,
    SamplingGrid grid,
    boolean pad,
    int background,
    boolean allowUpscale) {
  public RegionRequest {
    if (plane == null
        || grid == null
        || scene < 0
        || background < 0
        || background > 0xffffff
        || pad && grid.clipLastSample()) {
      throw new SlideException(ErrorCode.INVALID_REQUEST, "request");
    }
  }

  public static RegionRequest rgb8(
      long x, long y, long width, long height, int outWidth, int outHeight) {
    return rgb8(new SamplingGrid(new Rect0(x, y, width, height), outWidth, outHeight, false));
  }

  public static RegionRequest rgb8(SamplingGrid grid) {
    return new RegionRequest(0, PlaneSelection.DEFAULT, grid, false, 0xffffff, false);
  }

  public RegionRequest pad(int rgb) {
    return new RegionRequest(scene, plane, grid, true, rgb, allowUpscale);
  }

  public RegionRequest upscale() {
    return new RegionRequest(scene, plane, grid, pad, background, true);
  }
}
