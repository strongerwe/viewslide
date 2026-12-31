package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 为一种或多种切片格式提供受限探测和解码器工厂。
 *
 * <p>类型：interface；源文件：SlideProvider.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public interface SlideProvider {
  ProviderDescriptor descriptor();

  ProbeResult probe(ProbeInput input);

  Availability availability(RuntimeContext context);

  SlideDecoder open(ResolvedSource source, OpenOptions options);

  /** 同一进程状态的所有插件须返回同一稳定标识，无共享状态时留空。 */
  default String processScope() {
    return "";
  }
}
