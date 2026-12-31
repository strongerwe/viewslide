package io.github.strongerwe.viewslide.api;

/**
 * 传递目标展示瓦片的地址、布局、编码和质量。
 *
 * <p>类型：record；源文件：TileTarget.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record TileTarget(
    int z, long column, long row, int tileSize, int overlap, String format, int quality) {}
