package io.github.strongerwe.viewslide.api;

import java.util.*;

/**
 * 在引擎同步范围内按实际图像字节数淘汰最久未使用的展示结果。
 *
 * <p>类型：class；源文件：DisplayCache.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
final class DisplayCache {
  private final long capacity;
  private long bytes;
  long lookups;
  private final Map<Object, RenderResult> entries = new LinkedHashMap<>(16, 0.75f, true);

  DisplayCache(long capacity) {
    this.capacity = capacity;
  }

  RenderResult get(Object key) {
    if (capacity == 0) {
      return null;
    }
    lookups++;
    return entries.get(key);
  }

  void put(Object key, RenderResult value) {
    long size = value.size();
    if (size > capacity) {
      return;
    }
    var previous = entries.remove(key);
    if (previous != null) {
      bytes -= previous.size();
    }
    var iterator = entries.values().iterator();
    while (bytes > capacity - size) {
      bytes -= iterator.next().size();
      iterator.remove();
    }
    entries.put(key, value);
    bytes += size;
  }

  void clear() {
    entries.clear();
    bytes = 0;
  }
}
