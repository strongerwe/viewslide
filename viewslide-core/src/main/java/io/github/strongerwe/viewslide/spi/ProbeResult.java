package io.github.strongerwe.viewslide.spi;

/**
 * 以结构证据强度和完整性表示一次探测结果。
 *
 * <p>类型：record；源文件：ProbeResult.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record ProbeResult(int score, boolean complete) {
  public static final ProbeResult NONE = new ProbeResult(0, false);
}
