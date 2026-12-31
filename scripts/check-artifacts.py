"""检查默认候选 JAR 和源码的对应关系，并演练拒绝额外文件。"""
import hashlib
import io
from pathlib import Path
from xml.etree import ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
MODULES = {"core": ("api", "spi"), "testkit": ("testkit",), "dzi": ("dzi",)}
GROUP = "io.github.strongerwe"
NS = "{http://maven.apache.org/POM/4.0.0}"


def check_pom(path, allowed):
    model = ET.parse(path)
    if model.find(f".//{NS}systemPath") is not None:
        raise ValueError("systemPath")
    actual = []
    for dep in model.findall(f"{NS}dependencies/{NS}dependency"):
        if dep.findtext(NS + "scope", "compile") != "test":
            actual.append((dep.findtext(NS + "groupId"), dep.findtext(NS + "artifactId")))
    if actual != allowed:
        raise ValueError(f"Runtime dependencies in {path.name}: {actual}")


def check_jar(source, module):
    name = "viewslide-" + module
    project = ROOT / name
    metadata = f"META-INF/maven/{GROUP}/{name}/"
    allowed = {"META-INF/MANIFEST.MF", metadata + "pom.xml", metadata + "pom.properties"}
    prefix = GROUP.replace(".", "/") + "/viewslide/"
    packages = {prefix + package for package in MODULES[module]}
    source_files = project / "src/main/java"
    classes = project / "target/classes"
    for path in classes.rglob("*.class"):
        rel = path.relative_to(classes)
        java = rel.with_name(rel.stem.split("$")[0] + ".java")
        if rel.parent.as_posix() not in packages or not (source_files / java).is_file():
            raise ValueError(f"Unexpected class {rel}")
        allowed.add(rel.as_posix())
    with ZipFile(source) as jar:
        entries = [item.filename for item in jar.infolist() if not item.is_dir()]
        if len(entries) != len(allowed) or set(entries) != allowed:
            raise ValueError("Unexpected archive contents")
        if jar.read(metadata + "pom.xml") != (project / "pom.xml").read_bytes():
            raise ValueError("Unexpected POM")
        for entry in entries:
            if entry.endswith(".class") and jar.read(entry) != (classes / entry).read_bytes():
                raise ValueError("Unexpected bytecode")
    return len(entries)


check_pom(ROOT / "pom.xml", [])
for module in MODULES:
    directory = ROOT / ("viewslide-" + module)
    check_pom(directory / "pom.xml", [] if module == "core" else [(GROUP, "viewslide-core")])
    artifact, = (directory / "target").glob("*.jar")
    count = check_jar(artifact, module)
    print(artifact.name, count, hashlib.sha256(artifact.read_bytes()).hexdigest())
    invalid = io.BytesIO(artifact.read_bytes())
    with ZipFile(invalid, "a") as jar:
        jar.writestr("native/unauthorized.so", b"synthetic test only")
    try:
        check_jar(invalid, module)
    except ValueError as error:
        if str(error) != "Unexpected archive contents":
            raise
        print("Rejected simulated vendor file")
    else:
        raise RuntimeError("Unexpectedly accepted vendor file")
