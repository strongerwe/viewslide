package io.github.strongerwe.viewslide.api;

/**
 * 通过限定名和 Java 类型标识扩展元数据。
 *
 * <p>类型：record；源文件：MetadataKey.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record MetadataKey<T>(String name, Class<T> type) {
  public MetadataKey {
    if (!name.contains(".") || type == null) {
      throw new IllegalArgumentException("metadata key");
    }
  }
}
