package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;

/**
 * 限制插件探测时可以请求的字节数、成员数和访问时间。
 *
 * <p>类型：class；源文件：ProbeInput.java</p>
 * <p>创建时间：2026/12/28 15:12</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class ProbeInput {
  private final ResolvedSource source;
  private int bytes = 65536, members = 32;
  private final long start = System.nanoTime();

  public ProbeInput(ResolvedSource source) {
    this.source = source;
  }

  public SlideSource.Layout layout() {
    return source.layout();
  }

  public byte[] header(int count) {
    return read(null, count);
  }

  public byte[] read(String member, int count) {
    if (count < 0 || count > bytes || --members < 0 || System.nanoTime() - start > 1_000_000_000L) {
      throw new SlideException(ErrorCode.RESOURCE_LIMIT, "probe");
    }
    bytes -= count;
    var result = source.prefix(member, count);
    if (System.nanoTime() - start > 1_000_000_000L) {
      throw new SlideException(ErrorCode.RESOURCE_LIMIT, "probe");
    }
    return result;
  }
}
