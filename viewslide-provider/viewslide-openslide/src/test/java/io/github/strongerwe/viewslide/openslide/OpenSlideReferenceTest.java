package io.github.strongerwe.viewslide.openslide;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Properties;
import org.junit.jupiter.api.Test;

/**
 * 检验试读和验收清单的用途、格式与标定边界。
 *
 * <p>类型：class；源文件：OpenSlideReferenceTest.java</p>
 * <p>创建时间：2027/01/01 00:13</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2027/01/01
 */
class OpenSlideReferenceTest {
  private static Properties valid() {
    var ref = new Properties();
    ref.setProperty("purpose", "acceptance");
    ref.setProperty("authorized", "true");
    ref.setProperty("deidentified", "true");
    ref.setProperty("width", "512");
    ref.setProperty("height", "256");
    ref.setProperty("thumbnail", "false");
    ref.setProperty("edge.rgb", "ffee00");
    ref.setProperty("tolerance", "4");
    for (int i = 0; i < 2; i++) {
      String prefix = "level" + i + ".";
      ref.setProperty(prefix + "width", Long.toString(512 >> i));
      ref.setProperty(prefix + "height", Long.toString(256 >> i));
      ref.setProperty(prefix + "span", i == 0 ? "1" : "2");
      ref.setProperty(prefix + "x", "20");
      ref.setProperty(prefix + "y", "14");
      ref.setProperty(prefix + "rgb", "00Aacc");
    }
    return ref;
  }

  @Test
  void acceptanceRequiresBothDeclarationsAndAperio() {
    OpenSlideReference.validate(valid(), false);
    for (String key : new String[] {"authorized", "deidentified", "purpose"}) {
      var ref = valid();
      ref.remove(key);
      assertThrows(AssertionError.class, () -> OpenSlideReference.validate(ref, false), key);
    }
    var ref = valid();
    ref.setProperty("vendor", "hamamatsu");
    assertThrows(AssertionError.class, () -> OpenSlideReference.validate(ref, false));
  }

  @Test
  void trialCannotQualifyAsAcceptance() {
    var ref = valid();
    assertThrows(AssertionError.class, () -> OpenSlideReference.validate(ref, true));
    ref.setProperty("purpose", "trial");
    ref.setProperty("vendor", "aperio");
    assertThrows(AssertionError.class, () -> OpenSlideReference.validate(ref, false));
    ref.remove("authorized");
    ref.remove("deidentified");
    OpenSlideReference.validate(ref, true);
    ref.setProperty("vendor", "hamamatsu");
    OpenSlideReference.validate(ref, true);
    ref.setProperty("vendor", "other");
    assertThrows(AssertionError.class, () -> OpenSlideReference.validate(ref, true));
  }

  @Test
  void invalidOrMissingMarkersFailBeforeOpening() {
    var ref = valid();
    for (String key :
        new String[] {"thumbnail", "edge.rgb", "level0.x", "level1.rgb", "tolerance"}) {
      var missing = valid();
      missing.remove(key);
      assertThrows(AssertionError.class, () -> OpenSlideReference.validate(missing, false), key);
    }
    for (String[] pair :
        new String[][] {
          {"tolerance", "5"},
          {"tolerance", "-1"},
          {"thumbnail", "no"},
          {"level1.rgb", "12345"},
          {"edge.rgb", "a1000000"},
          {"level0.span", "0"},
          {"level1.x", "-1"},
          {"level1.width", "0"},
          {"level0.width", "513"},
          {"level1.y", "255"},
          {"level1.x", Long.toString(Long.MAX_VALUE)}
        }) {
      var invalid = valid();
      invalid.setProperty(pair[0], pair[1]);
      assertThrows(
          AssertionError.class, () -> OpenSlideReference.validate(invalid, false), pair[0]);
    }
    ref.setProperty("tolerance", "0");
    OpenSlideReference.validate(ref, false);
  }
}
