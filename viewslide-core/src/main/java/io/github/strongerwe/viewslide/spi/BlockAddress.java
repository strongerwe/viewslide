package io.github.strongerwe.viewslide.spi;

/**
 * 标识原生层中的压缩块位置。
 *
 * <p>类型：record；源文件：BlockAddress.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record BlockAddress(int level, long column, long row) {}
