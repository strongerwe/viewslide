package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.io.*;
import java.nio.file.*;

/**
 * 将入口和相对成员解析到授权的真实路径之内。
 *
 * <p>类型：class；源文件：ResolvedSource.java</p>
 * <p>创建时间：2026/12/28 15:12</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class ResolvedSource {
  private final SlideSource.Layout layout;
  private final Path root, entry;
  private final byte[] header;

  public ResolvedSource(SlideSource.Layout layout, Path root, Path entry, byte[] header) {
    this.layout = layout;
    this.entry = entry;
    this.header = header == null ? null : header.clone();
    try {
      this.root = root == null ? null : root.toRealPath();
    } catch (IOException e) {
      throw missing();
    }
  }

  public SlideSource.Layout layout() {
    return layout;
  }

  public Path entry() {
    return resolve(entry);
  }

  public Path member(String relative) {
    if (layout != SlideSource.Layout.FILE_SET && layout != SlideSource.Layout.DIRECTORY) {
      throw missing();
    }
    return resolve(Path.of(relative));
  }

  private Path resolve(Path relative) {
    if (relative == null
        || relative.isAbsolute()
        || !root.resolve(relative).normalize().startsWith(root)) {
      throw missing();
    }
    try {
      var path = root.resolve(relative).toRealPath();
      if (!path.startsWith(root)) {
        throw missing();
      }
      return path;
    } catch (IOException e) {
      throw missing();
    }
  }

  public byte[] header(int count) {
    return prefix(null, count);
  }

  byte[] prefix(String member, int count) {
    if (member == null && header != null) {
      return java.util.Arrays.copyOf(header, Math.min(count, header.length));
    }
    var path = member == null ? entry() : member(member);
    if (!Files.isRegularFile(path)) {
      throw missing();
    }
    try (var stream = Files.newInputStream(path)) {
      return stream.readNBytes(count);
    } catch (IOException e) {
      throw missing();
    }
  }

  private static SlideException missing() {
    return new SlideException(ErrorCode.INCOMPLETE_SOURCE, "resolve");
  }
}
