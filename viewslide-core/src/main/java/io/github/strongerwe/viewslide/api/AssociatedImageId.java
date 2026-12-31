package io.github.strongerwe.viewslide.api;

/**
 * 以名称标识缩略图、标签和厂商关联图。
 *
 * <p>类型：record；源文件：AssociatedImageId.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record AssociatedImageId(String value) {
  public static final AssociatedImageId THUMBNAIL = new AssociatedImageId("thumbnail"),
      LABEL = new AssociatedImageId("label");
}
