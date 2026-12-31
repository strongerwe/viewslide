package io.github.strongerwe.viewslide.api;

import java.util.*;

/**
 * 保存经校验的切片层表、来源、物镜和关联图声明。
 *
 * <p>类型：record；源文件：SlideMetadata.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record SlideMetadata(
    String providerId,
    List<Level> levels,
    OptionalDouble mpp,
    OptionalDouble objective,
    Set<AssociatedImageId> associated,
    String colorSpace) {
  public SlideMetadata {
    levels = List.copyOf(levels);
    associated = Set.copyOf(associated);
    if (levels.isEmpty()
        || providerId.isBlank()
        || colorSpace.isBlank()
        || !positive(mpp.orElse(1))
        || !positive(objective.orElse(1))) {
      throw invalid();
    }
    var base = levels.getFirst();
    Level previous = null;
    for (var level : levels) {
      if (level.width() <= 0
          || level.height() <= 0
          || !positive(level.scaleX())
          || !positive(level.scaleY())
          || (previous == null && (level.scaleX() != 1 || level.scaleY() != 1))
          || (previous != null
              && (level.scaleX() < previous.scaleX()
                  || level.scaleY() < previous.scaleY()
                  || level.equals(previous)))
          || Math.abs(base.width() / level.scaleX() - level.width()) >= 1
          || Math.abs(base.height() / level.scaleY() - level.height()) >= 1) {
        throw invalid();
      }
      previous = level;
    }
  }

  private static boolean positive(double v) {
    return v > 0 && Double.isFinite(v);
  }

  private static SlideException invalid() {
    return new SlideException(ErrorCode.INVALID_METADATA, "levels");
  }

  public long width() {
    return levels.getFirst().width();
  }

  public long height() {
    return levels.getFirst().height();
  }

  public int sceneCount() {
    return 1;
  }
}
