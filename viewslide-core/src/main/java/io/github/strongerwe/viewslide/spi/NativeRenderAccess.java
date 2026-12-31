package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 声明原生调色能力并执行一次选定的处理。
 *
 * <p>类型：interface；源文件：NativeRenderAccess.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public interface NativeRenderAccess {
  RenderCapabilities renderCapabilities();

  NativeResult render(NativeRenderRequest request);

  /** 仅当本次地址与厂商输出布局及编码参数完全匹配时返回真。 */
  default boolean matches(RenderRequest request, RenderRule rule) {
    return !rule.encoded();
  }
}
