"""在临时副本验证默认构建和有意破坏的测试，不改动工作区。"""
from pathlib import Path
from xml.etree import ElementTree
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]


def run(project, expected=None):
    command = ["./mvnw", "-B", "-ntp", *sys.argv[1:], "clean", "verify"]
    result = subprocess.run(command, cwd=project, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, text=True)
    if expected is None:
        print(result.stdout, end="")
        result.check_returncode()
    elif result.returncode == 0 or expected not in result.stdout:
        print(result.stdout, end="")
        sys.exit(f"Expected failure containing {expected}")
    else:
        print(f"Rejected as expected: {expected}")


def project_modules(directory):
    pom = ElementTree.parse(directory / "pom.xml")
    artifact = pom.findtext("{*}artifactId")
    if directory != ROOT and directory.name != artifact:
        sys.exit(f"Module directory {directory.relative_to(ROOT)} does not match artifactId {artifact}")
    # 同一个插件可以有多个验证 profile，按实际目录只检查一次。
    modules = sorted({entry.text for entry in pom.findall(".//{*}modules/{*}module")})
    if directory == ROOT / "example":
        for child in directory.glob("*/pom.xml"):
            name = child.parent.name
            if not re.fullmatch(r"example-[a-z0-9]+(?:-[a-z0-9]+)*", name):
                sys.exit(f"Expected example-xxx module name: {name}")
            if name not in modules:
                sys.exit(f"Missing module in example/pom.xml: {name}")
    for module in modules:
        project_modules(directory / module)
    return modules


with tempfile.TemporaryDirectory() as tmp:
    copy = Path(tmp)
    project_modules(ROOT / "example")
    for path in (".mvn", "scripts", *project_modules(ROOT)):
        shutil.copytree(ROOT / path, copy / path, ignore=shutil.ignore_patterns("target", "__pycache__"))
    for filename in ("pom.xml", "mvnw"):
        shutil.copy2(ROOT / filename, copy / filename)
    run(copy)
    source = copy / "viewslide-core/src/test"
    test = next(source.rglob("PixelBufferTest.java"))
    for other in source.rglob("*.java"):
        if other != test:
            other.unlink()
    original = test.read_text()
    test.write_text(original.replace("@Test", "@Test @org.junit.jupiter.api.Disabled"))
    run(copy, "No executed tests")
    test.write_text(original.replace("0x010203", "0x010204"))
    run(copy, "Failures: 1")
    test.unlink()
    run(copy, "No tests were executed")
