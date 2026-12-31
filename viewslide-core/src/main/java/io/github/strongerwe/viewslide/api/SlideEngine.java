package io.github.strongerwe.viewslide.api;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;

import io.github.strongerwe.viewslide.spi.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/**
 * 管理插件发现、打开交付、读取限额与会话关闭顺序。
 *
 * <p>类型：class；源文件：SlideEngine.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class SlideEngine implements AutoCloseable {
  /**
   * 组装显式插件、服务发现、执行器与资源限制。
   *
   * <p>类型：class；源文件：SlideEngine.java</p>
   * <p>创建时间：2026/12/28 15:13</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  public static final class Builder {
    private final List<SlideProvider> providers = new ArrayList<>();
    private ClassLoader discovery = Thread.currentThread().getContextClassLoader();
    private long timeout, limit = 256L << 20, cache;
    private ExecutorService executor;

    public Builder register(SlideProvider provider) {
      providers.add(provider);
      return this;
    }

    public Builder services(ClassLoader loader) {
      discovery = loader;
      return this;
    }

    public Builder executor(ExecutorService value) {
      executor = value;
      return this;
    }

    public Builder readTimeout(Duration value) {
      if (value.isNegative()) {
        throw new IllegalArgumentException("timeout");
      }
      timeout = value.toNanos();
      return this;
    }

    public Builder maxInFlightBytes(long value) {
      if (value < 1) {
        throw new IllegalArgumentException("budget");
      }
      limit = value;
      return this;
    }

    public Builder cacheBytes(long value) {
      if (value < 0) {
        throw new IllegalArgumentException("cache");
      }
      cache = value;
      return this;
    }

    public SlideEngine build() {
      var list = new ArrayList<>(providers);
      if (discovery != null) {
        ServiceLoader.load(SlideProvider.class, discovery).forEach(list::add);
      }
      return new SlideEngine(new Registry(list), this);
    }
  }

  private final Registry registry;
  private final Set<SlideSession> sessions = new HashSet<>();
  private final boolean owned;
  final ExecutorService executor;
  final long timeout;
  final DisplayCache cache;
  private final long limit;
  private long reserved;
  private int opening;
  private boolean closing;
  private final CompletableFuture<Void> closed = new CompletableFuture<>();

  private SlideEngine(Registry registry, Builder b) {
    this.registry = registry;
    timeout = b.timeout;
    limit = b.limit;
    owned = b.executor == null;
    executor = owned ? Executors.newVirtualThreadPerTaskExecutor() : b.executor;
    cache = new DisplayCache(b.cache);
  }

  public static Builder builder() {
    return new Builder();
  }

  public synchronized long inFlightBytes() {
    return reserved;
  }

  public synchronized int activeSessions() {
    return sessions.size();
  }

  public synchronized boolean isClosing() {
    return closing;
  }

  public synchronized long cacheLookups() {
    return cache.lookups;
  }

  synchronized void reserve(long bytes) {
    if (bytes < 0 || bytes > limit - reserved) {
      throw new SlideException(RESOURCE_LIMIT, "budget");
    }
    reserved += bytes;
  }

  synchronized void release(long bytes) {
    reserved -= bytes;
  }

  synchronized void check() {
    if (closing) {
      throw new SlideException(ENGINE_CLOSED, "engine");
    }
  }

  synchronized void remove(SlideSession session) {
    sessions.remove(session);
  }

  public SlideMetadata inspect(SlideSource source, OpenOptions options) {
    try (var session = open(source, options)) {
      return session.metadata();
    }
  }

  public SlideSession open(SlideSource input, OpenOptions options) {
    synchronized (this) {
      check();
      opening++;
    }
    try {
      var identity = input.identity();
      var selected = registry.select(input.resolve(), options);
      var scope = LibraryScope.of(selected.provider().processScope());
      synchronized (scope) {
        scope.check();
        check();
        var id = selected.descriptor().providerId();
        SlideDecoder decoder;
        try {
          decoder = selected.provider().open(input.resolve(), options);
        } catch (RuntimeException | LinkageError ex) {
          throw SlideException.wrap(ex, PROVIDER_UNAVAILABLE, "open", id);
        }
        try {
          var session = new SlideSession(this, input, identity, options, selected, scope, decoder);
          synchronized (this) {
            check();
            session.checkVersion();
            sessions.add(session);
          }
          return session;
        } catch (RuntimeException | LinkageError ex) {
          var error = SlideException.wrap(ex, INVALID_METADATA, "metadata", id);
          try {
            decoder.close();
          } catch (RuntimeException | LinkageError failure) {
            error.addSuppressed(new SlideException(CLOSE_FAILED, "rollback", id));
          }
          throw error;
        }
      }
    } finally {
      synchronized (this) {
        opening--;
        notifyAll();
      }
    }
  }

  static void await(CompletableFuture<Void> done) {
    try {
      done.join();
    } catch (CompletionException ex) {
      throw (RuntimeException) ex.getCause();
    }
  }

  @Override
  public void close() {
    boolean owner;
    synchronized (this) {
      owner = !closing;
      closing = true;
    }
    if (owner) {
      boolean interrupted = false;
      List<SlideSession> snapshot;
      synchronized (this) {
        while (opening > 0) {
          try {
            wait();
          } catch (InterruptedException ex) {
            interrupted = true;
          }
        }
        snapshot = List.copyOf(sessions);
        for (var session : snapshot) {
          session.cancelQueued(ENGINE_CLOSED);
        }
      }
      SlideException failure = null;
      for (var session : snapshot) {
        try {
          session.close();
        } catch (SlideException ex) {
          if (failure == null) {
            failure = ex;
          } else {
            failure.addSuppressed(ex);
          }
        }
      }
      if (owned) {
        executor.close();
      }
      synchronized (this) {
        cache.clear();
      }
      if (interrupted) {
        Thread.currentThread().interrupt();
      }
      if (failure == null) {
        closed.complete(null);
      } else {
        closed.completeExceptionally(failure);
      }
    }
    await(closed);
  }
}
