package io.github.strongerwe.viewslide.api;

import java.util.*;

/**
 * 限定要使用的提供者和打开时必需的能力。
 *
 * <p>类型：record；源文件：OpenOptions.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record OpenOptions(String providerId, Set<String> requiredFeatures) {
  public OpenOptions {
    requiredFeatures = Set.copyOf(requiredFeatures);
  }

  public static OpenOptions defaults() {
    return provider("");
  }

  public static OpenOptions provider(String id) {
    return new OpenOptions(Objects.requireNonNull(id), Set.of());
  }
}
