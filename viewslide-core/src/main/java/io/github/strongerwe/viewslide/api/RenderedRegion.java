package io.github.strongerwe.viewslide.api;

/**
 * 返回展示区域像素和实际执行的色彩步骤。
 *
 * <p>类型：record；源文件：RenderedRegion.java</p>
 * <p>创建时间：2026/12/28 15:19</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record RenderedRegion(PixelBuffer pixels, RenderSummary summary) {}
