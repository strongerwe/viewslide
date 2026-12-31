package io.github.strongerwe.viewslide.api;

/**
 * 描述当前切片实际支持的扩展和渲染功能。
 *
 * <p>类型：record；源文件：SlideCapabilities.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record SlideCapabilities(boolean associated, boolean encoded, RenderCapabilities render) {
  public static SlideCapabilities basic() {
    return new SlideCapabilities(false, false, RenderCapabilities.none());
  }
}
