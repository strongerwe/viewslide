package io.github.strongerwe.viewslide.testkit;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.spi.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 用屏障验证超时、排队取消、并发关闭与双失败。
 *
 * <p>类型：class；源文件：LifecycleTest.java</p>
 * <p>创建时间：2026/12/28 15:16</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
@Timeout(10)
class LifecycleTest {
  final SlideSource input = SyntheticSlides.coordinateGrid(512, 512, 1);
  final RegionRequest request = RegionRequest.rgb8(0, 0, 4, 4, 4, 4);
  final CompletableFuture<Void> entered = new CompletableFuture<>(),
      release = new CompletableFuture<>();
  final GridProvider plugin =
      new GridProvider() {
        @Override
        protected void beforeRead(LevelWindow w) {
          entered.complete(null);
          release.join();
        }
      };

  @Test
  void timeoutAndClose() throws Exception {
    try (var pool = Executors.newSingleThreadExecutor()) {
      var engine =
          SlideEngine.builder()
              .register(plugin)
              .executor(pool)
              .readTimeout(Duration.ofMillis(250))
              .build();
      var first = engine.open(input, OpenOptions.defaults());
      var second = engine.open(input, OpenOptions.defaults());
      try {
        var read =
            CompletableFuture.supplyAsync(
                () -> assertThrows(SlideException.class, () -> first.readRegion(request)));
        entered.get(3, TimeUnit.SECONDS);
        assertEquals(TIMEOUT, read.join().code());
        assertTrue(engine.inFlightBytes() > 0);
        var one = CompletableFuture.runAsync(engine::close);
        var two = CompletableFuture.runAsync(engine::close);
        while (!engine.isClosing()) {
          Thread.onSpinWait();
        }
        assertEquals(
            ENGINE_CLOSED,
            assertThrows(SlideException.class, () -> engine.open(input, OpenOptions.defaults()))
                .code());
        assertEquals(
            ENGINE_CLOSED,
            assertThrows(SlideException.class, () -> second.readRegion(request)).code());
        assertFalse(one.isDone() || two.isDone());
        assertTrue(plugin.closes.get() < 2);
        release.complete(null);
        one.join();
        two.join();
        assertEquals(2, plugin.closes.get());
        assertEquals(0, engine.inFlightBytes());
        assertEquals(1, pool.submit(() -> 1).get());
      } finally {
        release.complete(null);
        engine.close();
      }
    }
  }

  @Test
  void runningReadCompletesAndQueueCancels() throws Exception {
    try (var engine =
        SlideEngine.builder().register(plugin).readTimeout(Duration.ofSeconds(5)).build()) {
      var session = engine.open(input, OpenOptions.defaults());
      try {
        var active = CompletableFuture.supplyAsync(() -> session.readRegion(request));
        entered.get(3, TimeUnit.SECONDS);
        var queue =
            CompletableFuture.supplyAsync(
                () -> assertThrows(SlideException.class, () -> session.readRegion(request)));
        var closing = CompletableFuture.runAsync(session::close);
        assertEquals(SESSION_CLOSED, queue.get(2, TimeUnit.SECONDS).code());
        assertFalse(closing.isDone());
        assertEquals(0, plugin.closes.get());
        release.complete(null);
        assertEquals(4, active.join().width());
        closing.join();
        session.close();
        assertEquals(1, plugin.closes.get());
        assertEquals(1, plugin.reads.get());
      } finally {
        release.complete(null);
      }
    }
  }

  @Test
  void cleanupFailure() {
    var fault =
        new GridProvider() {
          @Override
          protected SlideDecoder decoder(List<Level> levels) {
            return new GridDecoder(levels) {
              @Override
              public DecodedWindow readWindow(LevelWindow w, PlaneSelection p) {
                throw new IllegalStateException("private");
              }

              @Override
              public void close() {
                super.close();
                throw new IllegalStateException("private");
              }
            };
          }
        };
    try (var engine = SlideEngine.builder().register(fault).build()) {
      var error =
          assertThrows(
              SlideException.class,
              () -> {
                try (var session = engine.open(input, OpenOptions.defaults())) {
                  session.readRegion(request);
                }
              });
      assertEquals(DECODE_FAILED, error.code());
      assertFalse(error.getMessage().contains("private"));
      assertEquals(CLOSE_FAILED, ((SlideException) error.getSuppressed()[0]).code());
      assertEquals(1, fault.closes.get());
    }
  }
}
