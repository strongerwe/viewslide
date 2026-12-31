package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 管理一次打开所拥有的窗口读取资源和可选扩展。
 *
 * <p>类型：interface；源文件：SlideDecoder.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public interface SlideDecoder extends AutoCloseable {
  SlideMetadata metadata();

  SlideCapabilities capabilities();

  DecodedWindow readWindow(LevelWindow window, PlaneSelection plane);

  /** 预检后估算读窗期间同时存活的像素缓冲总字节，包含原生缓冲。默认仅使用核心估算。 */
  default long decodePeakBytes(LevelWindow window) {
    return 0;
  }

  default List<MetadataExtension<?>> extensions() {
    return List.of();
  }

  default void validateWindow(LevelWindow window, PlaneSelection plane) {
    if (!plane.equals(PlaneSelection.DEFAULT)) {
      throw new SlideException(ErrorCode.UNSUPPORTED_FEATURE, "plane");
    }
  }

  @Override
  void close();
}
