package io.github.strongerwe.viewslide.spi;

/**
 * 报告插件运行状态及已加载的库版本。
 *
 * <p>类型：record；源文件：Availability.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public record Availability(boolean available, String libraryVersion) {}
