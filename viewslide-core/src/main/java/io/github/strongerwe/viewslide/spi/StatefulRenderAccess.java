package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 在独占区内设置并验证可恢复的厂商颜色状态。
 *
 * <p>类型：interface；源文件：StatefulRenderAccess.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public interface StatefulRenderAccess extends NativeRenderAccess {
  boolean baseline();

  void apply(RenderOptions options);

  void restore();
}
