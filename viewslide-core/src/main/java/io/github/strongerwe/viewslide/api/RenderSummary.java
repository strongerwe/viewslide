package io.github.strongerwe.viewslide.api;

import java.util.List;

/**
 * 记录实际执行的步骤、版本和本次缓存命中状态。
 *
 * <p>类型：record；源文件：RenderSummary.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RenderSummary(
    Operation operation,
    RenderOptions options,
    List<RenderStep> steps,
    String providerId,
    String providerVersion,
    String libraryVersion,
    String implementation,
    String colorSpace,
    boolean cacheHit) {
  public RenderSummary {
    steps = List.copyOf(steps);
  }

  RenderSummary hit() {
    return new RenderSummary(
        operation,
        options,
        steps,
        providerId,
        providerVersion,
        libraryVersion,
        implementation,
        colorSpace,
        true);
  }
}
