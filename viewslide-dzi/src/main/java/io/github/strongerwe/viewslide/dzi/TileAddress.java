package io.github.strongerwe.viewslide.dzi;

/**
 * 表示零基 DZI 层、列和行。
 *
 * <p>类型：record；源文件：TileAddress.java</p>
 * <p>创建时间：2026/12/28 15:19</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record TileAddress(int z, long column, long row) {}
