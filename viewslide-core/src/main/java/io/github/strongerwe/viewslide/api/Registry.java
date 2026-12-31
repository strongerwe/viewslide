package io.github.strongerwe.viewslide.api;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;

import io.github.strongerwe.viewslide.spi.*;
import java.util.*;

/**
 * 以共用的兼容性检查和结构评分选择唯一的可用提供者。
 *
 * <p>类型：class；源文件：Registry.java</p>
 * <p>创建时间：2026/12/28 15:12</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
final class Registry {
  private final Map<ProviderDescriptor, SlideProvider> providers = new LinkedHashMap<>();

  Registry(List<SlideProvider> list) {
    var ids = new HashSet<String>();
    for (var p : list) {
      var d = p.descriptor();
      if (d.spiMajor() != 1) {
        throw new SlideException(INCOMPATIBLE_SPI, "register", d.providerId());
      }
      if (!ids.add(d.providerId())) {
        throw new SlideException(DUPLICATE_PROVIDER, "register", d.providerId());
      }
      providers.put(d, p);
    }
  }

  /**
   * 保存已通过结构探测和运行条件检查的提供者。
   *
   * <p>类型：record；源文件：Registry.java</p>
   * <p>创建时间：2026/12/28 15:12</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  record Selection(ProviderDescriptor descriptor, SlideProvider provider, String libraryVersion) {}

  Selection select(ResolvedSource source, OpenOptions options) {
    int best = 0, priority = Integer.MIN_VALUE;
    var candidates = new ArrayList<Map.Entry<ProviderDescriptor, SlideProvider>>();
    boolean incomplete = false;
    for (var entry : providers.entrySet()) {
      var d = entry.getKey();
      if (!options.providerId().isEmpty() && !d.providerId().equals(options.providerId())
          || !d.layouts().contains(source.layout())) {
        continue;
      }
      var result = entry.getValue().probe(new ProbeInput(source));
      if (result.score() <= 0 || result.score() < best) {
        continue;
      }
      if (result.score() > best) {
        candidates.clear();
        best = result.score();
        incomplete = false;
      }
      if (result.complete()) {
        candidates.add(entry);
      } else {
        incomplete = true;
      }
    }
    if (incomplete) {
      throw new SlideException(INCOMPLETE_SOURCE, "probe");
    }
    if (candidates.isEmpty()) {
      throw new SlideException(UNSUPPORTED_FORMAT, "probe");
    }
    List<Selection> available = new ArrayList<>();
    boolean capable = false;
    for (var entry : candidates) {
      var d = entry.getKey();
      var p = entry.getValue();
      if (!d.features().containsAll(options.requiredFeatures())) {
        continue;
      }
      capable = true;
      Availability status;
      var scope = LibraryScope.of(p.processScope());
      synchronized (scope) {
        if (scope.invalid) {
          continue;
        }
        try {
          status = p.availability(RuntimeContext.current());
        } catch (RuntimeException | LinkageError e) {
          continue;
        }
      }
      if (!status.available() || d.priority() < priority) {
        continue;
      }
      if (d.priority() > priority) {
        available.clear();
        priority = d.priority();
      }
      available.add(new Selection(d, p, status.libraryVersion()));
    }
    if (available.isEmpty()) {
      throw new SlideException(
          capable ? PROVIDER_UNAVAILABLE : UNSUPPORTED_FEATURE, "availability");
    }
    if (available.size() > 1) {
      throw new SlideException(AMBIGUOUS_FORMAT, "probe");
    }
    return available.getFirst();
  }
}
