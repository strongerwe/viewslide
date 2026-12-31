package io.github.strongerwe.viewslide.api;

/**
 * 标识调用方可区分的切片读取失败原因。
 *
 * <p>类型：enum；源文件：ErrorCode.java</p>
 * <p>创建时间：2026/12/28 15:11</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public enum ErrorCode {
  DUPLICATE_PROVIDER,
  INCOMPATIBLE_SPI,
  UNSUPPORTED_FORMAT,
  AMBIGUOUS_FORMAT,
  INCOMPLETE_SOURCE,
  PROVIDER_UNAVAILABLE,
  UNSUPPORTED_FEATURE,
  INVALID_METADATA,
  INVALID_REQUEST,
  OUT_OF_BOUNDS,
  RESOURCE_LIMIT,
  DECODE_FAILED,
  SESSION_CLOSED,
  ENGINE_CLOSED,
  TIMEOUT,
  CLOSE_FAILED,
  STATE_RESTORE_FAILED,
  SOURCE_CHANGED
}
