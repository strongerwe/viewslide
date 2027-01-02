package acceptance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * 在加载原生库之前核对 OpenSlide 和 Sqray 的试读或验收参考清单。
 *
 * <p>类型：class；源文件：CheckReference.java</p>
 * <p>创建时间：2027/01/02 11:57</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2027/01/02
 */
public final class CheckReference {
  private CheckReference() {}

  public static void main(String[] args) {
    try {
      require(
          args.length == 2 || args.length == 3,
          "Usage: CheckReference.java <profile> <reference> [--color]");
      String profile = args[0];
      boolean trial =
          switch (profile) {
            case "trial-openslide", "trial-sqray" -> true;
            case "verify-openslide", "verify-sqray" -> false;
            default -> throw new IllegalArgumentException("Unknown reference profile");
          };
      boolean sqray = profile.endsWith("-sqray");
      boolean color = args.length == 3;
      require(!color || (sqray && "--color".equals(args[2])), "Invalid color option");
      var ref = read(args[1]);
      if (sqray) {
        validateSqray(ref, trial, Boolean.toString(color));
      } else {
        validateOpenSlide(ref, trial);
      }
      System.out.println("清单预检通过 " + profile + (color ? " --color" : "") + "。未读取切片，未执行验收。");
    } catch (IllegalArgumentException invalid) {
      System.err.println(invalid.getMessage());
      System.exit(1);
    }
  }

  public static Properties read(String file) {
    // Properties.load 默认后值覆盖前值，必须在解析转义后的键写入时发现重复。
    var ref =
        new Properties() {
          @Override
          public synchronized Object put(Object key, Object value) {
            if (containsKey(key)) {
              throw new IllegalStateException("Duplicate reference key");
            }
            return super.put(key, value);
          }
        };
    require(file != null && !file.isBlank(), "Missing reference file");
    try (var in = Files.newInputStream(Path.of(file))) {
      ref.load(in);
      return ref;
    } catch (IllegalStateException duplicate) {
      throw new IllegalArgumentException("Duplicate reference key");
    } catch (IOException | IllegalArgumentException invalid) {
      throw new IllegalArgumentException("Cannot read reference file");
    }
  }

  private static void require(boolean ok, String message) {
    if (!ok) {
      throw new IllegalArgumentException(message);
    }
  }

  private static void purpose(Properties ref, boolean trial) {
    if (trial) {
      require("trial".equals(ref.getProperty("purpose")), "Expected purpose=trial");
    } else {
      require(
          "acceptance".equals(ref.getProperty("purpose")),
          "Expected purpose=acceptance. Local trial cannot qualify as acceptance");
      require("true".equals(ref.getProperty("authorized")), "Missing authorization");
      require("true".equals(ref.getProperty("deidentified")), "Missing deidentification");
    }
  }

  private static long number(Properties ref, String key, long min, long max) {
    try {
      long value = Long.parseLong(ref.getProperty(key, ""));
      require(value >= min && value <= max, "Invalid " + key);
      return value;
    } catch (NumberFormatException invalid) {
      throw new IllegalArgumentException("Invalid numeric field " + key);
    }
  }

  private static void rgb(Properties ref, String key) {
    require(ref.getProperty(key, "").matches("[0-9a-fA-F]{6}"), "Invalid " + key);
  }

  public static void validateOpenSlide(Properties ref, boolean trial) {
    purpose(ref, trial);
    if (trial) {
      String vendor = ref.getProperty("vendor", "");
      require(vendor.equals("aperio") || vendor.equals("hamamatsu"), "Expected trial vendor");
    } else {
      require("aperio".equals(ref.getProperty("vendor", "aperio")), "Expected Aperio SVS");
    }
    require(ref.getProperty("tolerance", "").matches("[0-4]"), "Invalid tolerance");
    require(ref.getProperty("thumbnail", "").matches("true|false"), "Invalid thumbnail");
    rgb(ref, "edge.rgb");
    long width = number(ref, "width", 1, Long.MAX_VALUE);
    long height = number(ref, "height", 1, Long.MAX_VALUE);
    long previousSpan = 0;
    for (int i = 0; i < 2; i++) {
      String prefix = "level" + i + ".";
      long w = number(ref, prefix + "width", 1, width);
      long h = number(ref, prefix + "height", 1, height);
      if (i == 0) {
        require(w == width && h == height, "Invalid base level");
      } else {
        require(w < width || h < height, "Invalid pyramid");
      }
      long span = number(ref, prefix + "span", 1, Math.min(width, height));
      require(span > previousSpan, "Invalid " + prefix + "span");
      previousSpan = span;
      number(ref, prefix + "x", 0, width - span);
      number(ref, prefix + "y", 0, height - span);
      rgb(ref, prefix + "rgb");
    }
  }

  private static void positive(Properties ref, String key) {
    try {
      double value = Double.parseDouble(ref.getProperty(key, ""));
      require(Double.isFinite(value) && value > 0, "Invalid " + key);
    } catch (NumberFormatException invalid) {
      throw new IllegalArgumentException("Invalid " + key);
    }
  }

  private static String digest(Properties ref, String key) {
    String value = ref.getProperty(key, "");
    require(value.matches("[a-f0-9]{64}"), "Missing or invalid " + key);
    return value;
  }

  public static boolean validateSqray(Properties ref, boolean trial, String color) {
    purpose(ref, trial);
    require("true".equals(color) || "false".equals(color), "Invalid sqray.checkColor");
    int levels = (int) number(ref, "levels", 2, 64);
    var index = Pattern.compile("(?:level|color)\\.([0-9]+)\\..+");
    for (String key : ref.stringPropertyNames()) {
      var match = index.matcher(key);
      if (match.matches()) {
        String value = match.group(1);
        require(
            value.matches("0|[1-9][0-9]?") && Integer.parseInt(value) < levels,
            "Reference index outside declared levels");
      }
    }
    long tw = number(ref, "tileWidth", 128, Integer.MAX_VALUE);
    long th = number(ref, "tileHeight", 128, Integer.MAX_VALUE);
    require(tw * th <= Integer.MAX_VALUE / 4, "Invalid BGRA tile size");
    for (String key : List.of("mppX", "mppY", "objective")) {
      positive(ref, key);
    }
    long baseWidth = 0, baseHeight = 0;
    int previous = -1;
    for (int i = 0; i < levels; i++) {
      String prefix = "level." + i + ".";
      long w = number(ref, prefix + "width", 1, Integer.MAX_VALUE);
      long h = number(ref, prefix + "height", 1, Integer.MAX_VALUE);
      int shift = (int) number(ref, prefix + "shift", previous + 1, i == 0 ? 0 : 30);
      previous = shift;
      if (i == 0) {
        baseWidth = w;
        baseHeight = h;
      }
      // 右下 ROI 使用完整的本层像素。超出原图或有效层尺寸与倍率不符时不可对照。
      long step = 1L << shift;
      require(w == baseWidth / step && h == baseHeight / step, "Invalid " + prefix + "geometry");
      // DZI 网格向上取整。若多出一行或一列，按原生层尺寸取得的 corner 并非同一块有效区域。
      require(
          Math.ceilDiv(baseWidth, step) == w && Math.ceilDiv(baseHeight, step) == h,
          "DZI corner does not match native grid at level " + i);
      require(
          w >= 2 * tw && h >= th + 128 && w >= tw / 256 * 256 + 256 && h >= th / 256 * 256 + 256,
          "Reference grid too small at level " + i);
      for (String area : List.of("tile", "nextTile", "cross", "edge", "interior", "corner")) {
        digest(ref, prefix + area);
      }
    }
    if ("true".equals(color)) {
      validateColors(ref, levels);
      return true;
    }
    return false;
  }

  public static void validateColors(Properties ref, int levels) {
    for (String area : List.of("tile", "cross", "interior")) {
      boolean distinguishable = false;
      for (int i = 0; i < levels; i++) {
        String raw = digest(ref, "level." + i + "." + area);
        String prefix = "color." + i + "." + area;
        String real = digest(ref, prefix + ".real");
        String gorgeous = digest(ref, prefix + ".gorgeous");
        distinguishable |= !raw.equals(real) && !raw.equals(gorgeous) && !real.equals(gorgeous);
      }
      require(distinguishable, "Choose distinguishable markers for " + area);
    }
  }
}
