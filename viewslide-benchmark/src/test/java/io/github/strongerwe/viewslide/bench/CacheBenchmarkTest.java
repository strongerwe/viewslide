package io.github.strongerwe.viewslide.bench;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.strongerwe.viewslide.api.*;
import io.github.strongerwe.viewslide.dzi.*;
import io.github.strongerwe.viewslide.spi.*;
import io.github.strongerwe.viewslide.testkit.*;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * 在同一固定地址序列下测量缓存关闭、首次读取和命中耗时。
 *
 * <p>类型：class；源文件：CacheBenchmarkTest.java</p>
 * <p>创建时间：2026/12/28 15:28</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class CacheBenchmarkTest {
  @Test
  void compare() throws Exception {
    var source =
        SyntheticSlides.coordinateGrid(4096, 4096, 1, 4, 16)
            .identified("benchmark", "GRID", "1"::toString);
    var renderer = DziRenderer.defaults();
    var layout = DziLayout.png(256, 0);
    var options = RenderOptions.auto().withGamma(1.2);
    var reference = new ArrayList<byte[]>();
    var rows = new ArrayList<String>();
    rows.add("mode,count,p50_us,p95_us,peak_heap_pool_bytes,errors,handles,inflight_bytes");
    for (String mode : List.of("off", "cold", "hit")) {
      var provider = SyntheticSlides.provider();
      long[] nanos = new long[64];
      int errors = 0;
      var engine =
          SlideEngine.builder()
              .register(provider)
              .cacheBytes(mode.equals("off") ? 0 : 32L << 20)
              .build();
      var pools =
          ManagementFactory.getMemoryPoolMXBeans().stream()
              .filter(p -> p.getType() == MemoryType.HEAP)
              .toList();
      try (engine;
          var s = engine.open(source, OpenOptions.defaults())) {
        if (mode.equals("hit")) {
          for (int i = 0; i < 64; i++) {
            renderer.readTile(s, layout, new TileAddress(11, i % 8, i / 8), options);
          }
        }
        for (var pool : pools) {
          pool.resetPeakUsage();
        }
        for (int i = 0; i < nanos.length; i++) {
          var address = new TileAddress(11, i % 8, i / 8);
          long start = System.nanoTime();
          try {
            var tile = renderer.readTile(s, layout, address, options);
            nanos[i] = System.nanoTime() - start;
            assertEquals(mode.equals("hit"), tile.summary().cacheHit());
            if (mode.equals("off")) {
              reference.add(tile.bytes());
            } else {
              assertArrayEquals(reference.get(i), tile.bytes());
            }
          } catch (SlideException e) {
            errors++;
          }
        }
      }
      long peak = pools.stream().mapToLong(p -> p.getPeakUsage().getUsed()).sum();
      Arrays.sort(nanos);
      int handles = provider.opens.get() - provider.closes.get();
      String row =
          mode
              + ","
              + nanos.length
              + ","
              + nanos[31] / 1000
              + ","
              + nanos[60] / 1000
              + ","
              + peak
              + ","
              + errors
              + ","
              + handles
              + ","
              + engine.inFlightBytes();
      rows.add(row);
      System.out.println("GRID benchmark " + row);
      assertEquals(0, errors);
      assertEquals(0, handles);
      assertEquals(0, engine.activeSessions());
      assertEquals(0, engine.inFlightBytes());
    }
    Files.write(Path.of("target", "benchmark.csv"), rows);
  }
}
