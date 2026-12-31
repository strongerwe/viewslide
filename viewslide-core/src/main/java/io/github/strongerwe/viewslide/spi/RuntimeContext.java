package io.github.strongerwe.viewslide.spi;

/**
 * 提供可用性检查所需的运行平台信息。
 *
 * <p>类型：record；源文件：RuntimeContext.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RuntimeContext(String os, String arch) {
  public static RuntimeContext current() {
    return new RuntimeContext(System.getProperty("os.name"), System.getProperty("os.arch"));
  }
}
