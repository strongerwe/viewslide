package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 为指定键生成独立的不可变元数据快照。
 *
 * <p>类型：interface；源文件：MetadataExtension.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public interface MetadataExtension<T> {
  MetadataKey<T> key();

  T snapshot();
}
