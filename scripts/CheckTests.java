import java.nio.file.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/**
 * 汇总本模块实际执行的测试并拒绝空报告或全跳过。
 *
 * <p>类型：class；源文件：CheckTests.java</p>
 * <p>创建时间：2026/12/28 15:06</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public class CheckTests {
  public static void main(String[] args) throws Exception {
    var factory = DocumentBuilderFactory.newInstance();
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    var parser = factory.newDocumentBuilder();
    int executed = 0, skipped = 0;
    String report = args.length == 2 ? "TEST-" + args[1] + ".xml" : "TEST-*.xml";
    try (var files = Files.newDirectoryStream(Path.of(args[0]), report)) {
      for (var file : files) {
        var cases = parser.parse(file.toFile()).getElementsByTagName("testcase");
        for (int i = 0; i < cases.getLength(); i++) {
          var test = (Element) cases.item(i);
          if (test.getElementsByTagName("skipped").getLength() > 0) {
            skipped++;
          } else {
            executed++;
          }
          if (test.getElementsByTagName("failure").getLength()
                  + test.getElementsByTagName("error").getLength()
              > 0) {
            throw new IllegalStateException("Test failed");
          }
        }
      }
    }
    System.out.printf("Executed %d tests, skipped %d%n", executed, skipped);
    if (executed == 0) {
      throw new IllegalStateException("No executed tests");
    }
  }
}
