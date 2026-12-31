package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 按原生块地址读取未经展示处理的压缩图像。
 *
 * <p>类型：interface；源文件：EncodedTileAccess.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public interface EncodedTileAccess {
  EncodedBlock readEncoded(BlockAddress address, PlaneSelection plane);
}
