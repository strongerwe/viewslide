package io.github.strongerwe.viewslide.spi;

import io.github.strongerwe.viewslide.api.*;
import java.util.*;

/**
 * 携带解码像素及其真实原生层覆盖。
 *
 * <p>类型：record；源文件：DecodedWindow.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record DecodedWindow(LevelWindow window, PixelBuffer pixels) {}
