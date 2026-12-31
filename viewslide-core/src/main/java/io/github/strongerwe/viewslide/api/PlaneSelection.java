package io.github.strongerwe.viewslide.api;

/**
 * 选择切片通道和焦平面，默认使用明场合成平面。
 *
 * <p>类型：record；源文件：PlaneSelection.java</p>
 * <p>创建时间：2026/12/28 15:07</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record PlaneSelection(int channel, int focus) {
  public static final PlaneSelection DEFAULT = new PlaneSelection(-1, 0);
}
