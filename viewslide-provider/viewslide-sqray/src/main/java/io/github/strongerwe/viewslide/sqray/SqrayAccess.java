package io.github.strongerwe.viewslide.sqray;

import io.github.strongerwe.viewslide.api.LevelWindow;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;

/**
 * 隔离 Sqray 句柄操作，供真实绑定和故障注入共用。
 *
 * <p>类型：interface；源文件：SqrayAccess.java</p>
 * <p>创建时间：2026/12/31 23:55</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
interface SqrayAccess {
  MemorySegment open(Path path);

  SqrayLibrary.Info inspect(MemorySegment handle);

  void read(MemorySegment handle, MemorySegment dest, LevelWindow window, SqrayLibrary.Info info);

  void correct(MemorySegment handle, boolean enabled, int style);

  void close(MemorySegment handle);
}
