package io.github.strongerwe.viewslide.api;

/**
 * 将展示区域或瓦片与本次颜色参数绑定。
 *
 * <p>类型：record；源文件：RenderRequest.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RenderRequest(RegionRequest region, TileTarget tile, RenderOptions options) {
  public Operation operation() {
    return tile == null ? Operation.REGION : Operation.TILE;
  }
}
