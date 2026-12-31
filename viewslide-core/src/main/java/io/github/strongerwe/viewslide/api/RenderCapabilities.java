package io.github.strongerwe.viewslide.api;

import java.util.*;

/**
 * 按展示操作列出厂商明确支持的调色组合。
 *
 * <p>类型：record；源文件：RenderCapabilities.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RenderCapabilities(Map<Operation, List<RenderRule>> rules, boolean rawAvailable) {
  public RenderCapabilities {
    var copy = new EnumMap<Operation, List<RenderRule>>(Operation.class);
    rules.forEach((op, list) -> copy.put(op, List.copyOf(list)));
    rules = Map.copyOf(copy);
  }

  public static RenderCapabilities none() {
    return new RenderCapabilities(Map.of(), true);
  }
}
