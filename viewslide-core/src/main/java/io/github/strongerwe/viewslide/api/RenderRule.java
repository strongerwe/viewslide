package io.github.strongerwe.viewslide.api;

import java.util.*;

/**
 * 描述厂商校正风格、可用的 gamma 范围和输出约束。
 *
 * <p>类型：record；源文件：RenderRule.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RenderRule(
    RenderStep step,
    Set<String> styles,
    double minGamma,
    double maxGamma,
    boolean softwareAfter,
    boolean encoded,
    String colorSpace,
    String version) {
  public RenderRule {
    styles = Set.copyOf(styles);
    if (step == RenderStep.JAVA_PIXEL
        || step == null
        || colorSpace.isBlank()
        || version.isBlank()
        || !(minGamma > 0 && maxGamma >= minGamma && maxGamma <= 10)) {
      throw new IllegalArgumentException("render rule");
    }
  }
}
