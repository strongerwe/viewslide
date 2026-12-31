package io.github.strongerwe.viewslide.api;

/**
 * 表达原生层上的整数像素窗口。
 *
 * <p>类型：record；源文件：LevelWindow.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record LevelWindow(int level, long x, long y, int width, int height) {}
