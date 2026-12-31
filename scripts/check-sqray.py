"""用临时占位文件确认 Sqray 验收入口拒绝缺件和试读。全程不需要厂商库或切片。"""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]


def reject(project, expected, *args):
    cmd = ["./mvnw", "-B", "-ntp", "-Pverify-sqray", *sys.argv[1:], *args, "clean", "verify"]
    result = subprocess.run(cmd, cwd=project, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, text=True)
    if result.returncode == 0 or expected not in result.stdout:
        print(result.stdout, end="")
        sys.exit(f"Expected failure containing {expected}")
    print(f"Rejected as expected: {expected}")


with tempfile.TemporaryDirectory() as tmp:
    base = Path(tmp)
    project = base / "project"
    for path in (".mvn", "scripts", "viewslide-core", "viewslide-testkit", "viewslide-dzi",
                 "viewslide-provider"):
        shutil.copytree(ROOT / path, project / path,
                        ignore=shutil.ignore_patterns("target", "__pycache__"))
    for path in ("pom.xml", "mvnw"):
        shutil.copy2(ROOT / path, project / path)
    library = base / "placeholder"
    sample = base / "empty"
    reference = base / "reference.properties"
    library.touch()
    sample.touch()
    reference.write_text("purpose=trial\n")
    options = [f"-Dsqray.library={library}", f"-Dsqray.sample={sample}",
               f"-Dsqray.reference={reference}"]
    reject(project, "Sqray library missing")
    reject(project, "Authorized Sqray sample missing", *options[:1])
    reject(project, "Independent Sqray reference missing", *options[:2])
    reject(project, "requires SqrayReferenceIT", *options, "-Dsqray.integration=SqrayTrialIT")
    reject(project, "No executed tests", *options, "-Dtest=*Test")
    reject(project, "Local trial cannot qualify", *options)
    reference.write_text("purpose=acceptance\n")
    reject(project, "Missing authorization", *options)
    reference.write_text("purpose=acceptance\nauthorized=true\ndeidentified=false\n")
    reject(project, "Missing deidentification", *options)
    reference.write_text("purpose=acceptance\nauthorized=true\ndeidentified=true\n"
                         "levels=2\ntileWidth=256\ntileHeight=256\n"
                         + "level.0.tile=" + "a" * 64 + "\n")
    reject(project, "Invalid sqray.checkColor", *options, "-Dsqray.checkColor=typo")
    reject(project, "Missing or invalid color.0.tile.real", *options, "-Dsqray.checkColor=true")
