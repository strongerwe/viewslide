package io.github.strongerwe.viewslide.sqray;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 单独运行只读试片，禁止将试读结果作为厂商插件验收记录。
 *
 * <p>类型：class；源文件：SqrayTrialIT.java</p>
 * <p>创建时间：2026/12/31 22:16</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/31
 */
class SqrayTrialIT {
  @Test
  void localTrial() throws Exception {
    var ref = SqrayReferenceIT.loadReference();
    assertEquals("trial", ref.getProperty("purpose"));
    SqrayReferenceIT.compare(ref);
  }
}
