package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 在加载原生库前公开插件身份、布局和潜在能力。
 *
 * <p>类型：record；源文件：ProviderDescriptor.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record ProviderDescriptor(
    String providerId,
    String version,
    int spiMajor,
    Set<String> formats,
    Set<SlideSource.Layout> layouts,
    Set<String> features,
    int priority) {
  public ProviderDescriptor {
    formats = Set.copyOf(formats);
    layouts = Set.copyOf(layouts);
    features = Set.copyOf(features);
    if (providerId.isBlank() || version.isBlank() || formats.isEmpty() || layouts.isEmpty()) {
      throw new IllegalArgumentException("descriptor");
    }
  }
}
