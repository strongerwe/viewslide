package io.github.strongerwe.viewslide.api;

import io.github.strongerwe.viewslide.spi.ResolvedSource;
import java.nio.file.Path;
import java.util.function.Supplier;

/**
 * 保存调用方授权的输入位置及可选的可信数据身份。
 *
 * <p>类型：class；源文件：SlideSource.java</p>
 * <p>创建时间：2026/12/28 15:12</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class SlideSource {
  /**
   * 标识单文件、相对文件集、目录和内存输入。
   *
   * <p>类型：enum；源文件：SlideSource.java</p>
   * <p>创建时间：2026/12/28 15:12</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  public enum Layout {
    FILE,
    FILE_SET,
    DIRECTORY,
    MEMORY
  }

  /**
   * 组合隔离域、数据标识及整套输入的版本。
   *
   * <p>类型：record；源文件：SlideSource.java</p>
   * <p>创建时间：2026/12/28 15:12</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  public record Identity(String domain, String sourceId, String revision) {
    public Identity {
      if (domain.isBlank() || sourceId.isBlank() || revision.isBlank()) {
        throw new IllegalArgumentException("identity");
      }
    }
  }

  private final ResolvedSource source;
  private final Supplier<Identity> probe;

  private SlideSource(ResolvedSource source, Supplier<Identity> probe) {
    this.source = source;
    this.probe = probe;
  }

  public static SlideSource memory(byte[] header) {
    return new SlideSource(new ResolvedSource(Layout.MEMORY, null, null, header), null);
  }

  public static SlideSource file(Path entry) {
    return new SlideSource(
        new ResolvedSource(
            Layout.FILE, entry.toAbsolutePath().getParent(), entry.getFileName(), null),
        null);
  }

  public static SlideSource fileSet(Path root, Path relative) {
    return new SlideSource(new ResolvedSource(Layout.FILE_SET, root, relative, null), null);
  }

  public static SlideSource directory(Path root) {
    return new SlideSource(new ResolvedSource(Layout.DIRECTORY, root, Path.of(""), null), null);
  }

  public SlideSource identified(String domain, String id, Supplier<String> revision) {
    return new SlideSource(source, () -> new Identity(domain, id, revision.get()));
  }

  Identity identity() {
    return probe == null ? null : probe.get();
  }

  ResolvedSource resolve() {
    return source;
  }
}
