package io.github.strongerwe.viewslide.api;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 按进程内实际库标识共享互斥区并隔离恢复失败的库。
 *
 * <p>类型：class；源文件：LibraryScope.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
final class LibraryScope {
  private static final ConcurrentHashMap<String, LibraryScope> SCOPES = new ConcurrentHashMap<>();
  final boolean shared;
  volatile boolean invalid;

  private LibraryScope(boolean shared) {
    this.shared = shared;
  }

  static LibraryScope of(String id) {
    return id.isEmpty()
        ? new LibraryScope(false)
        : SCOPES.computeIfAbsent(id, key -> new LibraryScope(true));
  }

  void check() {
    if (invalid) {
      throw new SlideException(ErrorCode.PROVIDER_UNAVAILABLE, "library");
    }
  }
}
