package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 提供已协商的读取阶段、有效参数和原生窗口或输入像素。
 *
 * <p>类型：record；源文件：NativeRenderRequest.java</p>
 * <p>创建时间：2026/12/28 15:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record NativeRenderRequest(
    RenderRequest target, RenderRule rule, LevelWindow window, PixelBuffer input) {}
