package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 按需读取切片实际包含的关联图。
 *
 * <p>类型：interface；源文件：AssociatedImageAccess.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public interface AssociatedImageAccess {
  Optional<PixelBuffer> readAssociated(AssociatedImageId id);
}
