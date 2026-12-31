package io.github.strongerwe.viewslide.openslide;

import org.junit.jupiter.api.Test;

/**
 * 依据预先登记的独立参考核对授权 SVS 的两层位置、边缘及关联图。
 *
 * <p>类型：class；源文件：ReferenceTest.java</p>
 * <p>创建时间：2026/12/28 15:26</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
class ReferenceTest {
  @Test
  void svs() throws Exception {
    OpenSlideReference.run(false);
  }
}
