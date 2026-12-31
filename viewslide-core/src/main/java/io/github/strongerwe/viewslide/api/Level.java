package io.github.strongerwe.viewslide.api;

/**
 * 记录原生层尺寸及每个像素覆盖的两轴原图跨度。
 *
 * <p>类型：record；源文件：Level.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record Level(long width, long height, double scaleX, double scaleY) {}
