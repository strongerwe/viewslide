package io.github.strongerwe.viewslide.api;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;

import io.github.strongerwe.viewslide.spi.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

/**
 * 串行执行一次切片打开后的读取并管理排队、超时与安全释放。
 *
 * <p>类型：class；源文件：SlideSession.java</p>
 * <p>创建时间：2026/12/28 15:14</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class SlideSession implements AutoCloseable {
  final SlideEngine engine;
  final LibraryScope scope;
  final SlideDecoder decoder;
  final SlideMetadata metadata;
  final SlideCapabilities capabilities;
  final Registry.Selection provider;
  final OpenOptions options;
  final Object cacheIdentity;
  private final SlideSource input;
  private final SlideSource.Identity identity;
  private final Map<MetadataKey<?>, Object> extensions = new HashMap<>();
  private final Set<Job<?>> pending = new HashSet<>();
  private final CompletableFuture<Void> closed = new CompletableFuture<>();
  private boolean closing, changed, poisoned;
  private Job<?> active;

  SlideSession(
      SlideEngine engine,
      SlideSource input,
      SlideSource.Identity identity,
      OpenOptions options,
      Registry.Selection provider,
      LibraryScope scope,
      SlideDecoder decoder) {
    this.engine = engine;
    this.input = input;
    this.identity = identity;
    this.options = options;
    this.provider = provider;
    this.scope = scope;
    this.decoder = decoder;
    cacheIdentity = identity == null ? new Object() : identity;
    metadata = decoder.metadata();
    if (!metadata.providerId().equals(provider.descriptor().providerId())) {
      throw new SlideException(INVALID_METADATA, "provider");
    }
    var declared = decoder.capabilities();
    var render =
        decoder instanceof NativeRenderAccess access
            ? access.renderCapabilities()
            : RenderCapabilities.none();
    if (!declared.render().equals(render)) {
      throw new SlideException(INVALID_METADATA, "capabilities");
    }
    capabilities =
        new SlideCapabilities(
            declared.associated() && decoder instanceof AssociatedImageAccess,
            declared.encoded() && decoder instanceof EncodedTileAccess,
            render);
    for (var extension : decoder.extensions()) {
      var key = extension.key();
      if (extensions.put(key, key.type().cast(Objects.requireNonNull(extension.snapshot())))
          != null) {
        throw new SlideException(INVALID_METADATA, "extension");
      }
    }
  }

  void checkVersion() {
    if (identity != null && !changed) {
      try {
        changed = !identity.equals(input.identity());
      } catch (RuntimeException ex) {
        changed = true;
      }
    }
    if (changed) {
      throw new SlideException(SOURCE_CHANGED, "revision");
    }
  }

  private void check() {
    engine.check();
    scope.check();
    if (closing || poisoned) {
      throw new SlideException(SESSION_CLOSED, "session");
    }
    checkVersion();
  }

  public SlideMetadata metadata() {
    synchronized (engine) {
      check();
      return metadata;
    }
  }

  public SlideCapabilities capabilities() {
    synchronized (engine) {
      check();
      return capabilities;
    }
  }

  public <T> Optional<T> metadataExtension(MetadataKey<T> key) {
    synchronized (engine) {
      check();
      return Optional.ofNullable(key.type().cast(extensions.get(key)));
    }
  }

  public Optional<PixelBuffer> readAssociated(AssociatedImageId id) {
    return read(
        () -> {
          if (!capabilities.associated()) {
            throw new SlideException(UNSUPPORTED_FEATURE, "associated");
          }
          return ((AssociatedImageAccess) decoder).readAssociated(id);
        });
  }

  public PixelBuffer readRegion(RegionRequest request) {
    return read(
        () -> {
          if (!capabilities.render().rawAvailable()) {
            throw new SlideException(UNSUPPORTED_FEATURE, "raw");
          }
          var plan = RegionPlan.create(metadata, request, decoder);
          engine.reserve(plan.bytes());
          try {
            return plan.sample(plan.decode(decoder), RenderOptions.auto());
          } finally {
            engine.release(plan.bytes());
          }
        });
  }

  <T> T read(Supplier<T> action) {
    var job = new Job<T>(action);
    synchronized (engine) {
      check();
      pending.add(job);
    }
    try {
      engine.executor.execute(job);
    } catch (RejectedExecutionException e) {
      synchronized (engine) {
        job.cancel(RESOURCE_LIMIT);
      }
    }
    try {
      if (engine.timeout == 0) {
        return job.done.join();
      }
      return job.done.get(
          Math.max(0, engine.timeout - (System.nanoTime() - job.start)), TimeUnit.NANOSECONDS);
    } catch (ExecutionException | CompletionException ex) {
      if (ex.getCause() instanceof Error e) {
        throw e;
      }
      throw (RuntimeException) ex.getCause();
    } catch (TimeoutException | InterruptedException ex) {
      if (ex instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      synchronized (engine) {
        if (!job.done.isDone()) {
          job.cancel(TIMEOUT);
          throw new SlideException(TIMEOUT, "read");
        }
      }
      try {
        return job.done.join();
      } catch (CompletionException failure) {
        throw (RuntimeException) failure.getCause();
      }
    }
  }

  void poison() {
    synchronized (engine) {
      poisoned = true;
      if (scope.shared) {
        scope.invalid = true;
      }
    }
  }

  void stage(Object key, RenderResult value) {
    active.key = key;
    active.value = value;
  }

  void cancelQueued(ErrorCode reason) {
    for (var job : List.copyOf(pending)) {
      job.cancel(reason);
    }
  }

  /**
   * 区分调用方截止时间与底层资源真实退出时刻。
   *
   * <p>类型：class；源文件：SlideSession.java</p>
   * <p>创建时间：2026/12/28 15:14</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  private final class Job<T> implements Runnable {
    final CompletableFuture<T> done = new CompletableFuture<>();
    final long start = System.nanoTime();
    final Supplier<T> action;
    Object key;
    RenderResult value;

    Job(Supplier<T> action) {
      this.action = action;
    }

    void cancel(ErrorCode reason) {
      pending.remove(this);
      done.completeExceptionally(new SlideException(reason, "read"));
    }

    boolean expired() {
      return engine.timeout > 0 && System.nanoTime() - start >= engine.timeout;
    }

    @Override
    public void run() {
      T result = null;
      Throwable error = null;
      synchronized (scope) {
        synchronized (engine) {
          if (!pending.remove(this)) {
            return;
          }
          try {
            check();
          } catch (RuntimeException ex) {
            done.completeExceptionally(ex);
            return;
          }
          if (expired()) {
            cancel(TIMEOUT);
            return;
          }
          active = this;
        }
        try {
          result = action.get();
        } catch (RuntimeException | LinkageError ex) {
          error = SlideException.wrap(ex, DECODE_FAILED, "read", metadata.providerId());
        } catch (Error failure) {
          error = failure;
        }
        synchronized (engine) {
          active = null;
          engine.notifyAll();
          try {
            if (error == null) {
              scope.check();
              checkVersion();
            }
            if (expired()) {
              cancel(TIMEOUT);
            }
            if (error == null
                && !done.isDone()
                && value != null
                && !closing
                && !engine.isClosing()) {
              engine.cache.put(key, value);
            }
          } catch (RuntimeException ex) {
            error = ex;
          }
          if (error == null) {
            done.complete(result);
            return;
          }
        }
      }
      if (poisoned) {
        try {
          SlideSession.this.close();
        } catch (SlideException ex) {
          if (error == null) {
            error = ex;
          } else {
            error.addSuppressed(ex);
          }
        }
      }
      if (!done.completeExceptionally(error)) {
        System.getLogger(SlideSession.class.getName())
            .log(
                System.Logger.Level.WARNING,
                "Late read failure: {0}",
                error instanceof SlideException s ? s.code() : DECODE_FAILED);
      }
    }
  }

  @Override
  public void close() {
    boolean owner;
    boolean interrupted = false;
    synchronized (engine) {
      owner = !closing;
      if (owner) {
        closing = true;
        cancelQueued(SESSION_CLOSED);
        while (active != null) {
          try {
            engine.wait();
          } catch (InterruptedException e) {
            interrupted = true;
          }
        }
      }
    }
    if (owner) {
      try {
        synchronized (scope) {
          decoder.close();
        }
        closed.complete(null);
      } catch (RuntimeException | LinkageError ex) {
        closed.completeExceptionally(
            new SlideException(CLOSE_FAILED, "close", metadata.providerId()));
      } finally {
        engine.remove(this);
        if (interrupted) {
          Thread.currentThread().interrupt();
        }
      }
    }
    SlideEngine.await(closed);
  }
}
