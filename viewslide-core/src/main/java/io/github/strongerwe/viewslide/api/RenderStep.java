package io.github.strongerwe.viewslide.api;

/**
 * 标记实际执行颜色调整的方式。
 *
 * <p>类型：enum；源文件：RenderStep.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public enum RenderStep {
  NATIVE_ARGUMENT,
  NATIVE_STATE,
  NATIVE_PIXEL,
  JAVA_PIXEL
}
