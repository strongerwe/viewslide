"""在隔离副本用占位文件检查 Sqray 试读、验收和报告隐私。"""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]


def reject(project, expected, *args, profile="verify-sqray", phase="verify"):
    cmd = ["./mvnw", "-B", "-ntp", "-P" + profile, *sys.argv[1:], *args, "clean", phase]
    result = subprocess.run(cmd, cwd=project, stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, text=True)
    if result.returncode == 0 or expected not in result.stdout:
        print(result.stdout, end="")
        sys.exit(f"Expected failure containing {expected}")
    for report in project.glob("**/target/surefire-reports/*"):
        if report.is_file():
            data = report.read_bytes()
            if any(path.name.encode() in data for path in (library, sample, reference)):
                sys.exit(f"Sqray input leaked into {report.relative_to(project)}")
    print(f"Rejected {profile}: {expected}", flush=True)


with tempfile.TemporaryDirectory() as tmp:
    base = Path(tmp)
    project = base / "project"
    for path in (".mvn", "scripts", "viewslide-core", "viewslide-testkit", "viewslide-dzi",
                 "viewslide-provider"):
        shutil.copytree(ROOT / path, project / path,
                        ignore=shutil.ignore_patterns("target", "__pycache__"))
    for path in ("pom.xml", "mvnw"):
        shutil.copy2(ROOT / path, project / path)
    library = base / "private-test-library.so"
    sample = base / "private-test-slide.sdpc"
    reference = base / "private-test-reference.properties"
    library.touch()
    sample.touch()
    reference.write_text("purpose=trial\n")
    options = [f"-Dsqray.library={library}", f"-Dsqray.sample={sample}",
               f"-Dsqray.reference={reference}"]
    reject(project, "Sqray library missing", phase="validate")
    reject(project, "Sqray library missing", profile="trial-sqray", phase="validate")
    reject(project, "Authorized Sqray sample missing", *options[:1], phase="validate")
    reject(project, "Independent Sqray reference missing", *options[:2], phase="validate")
    reject(project, "requires SqrayReferenceIT", *options, "-Dsqray.integration=SqrayTrialIT",
           phase="validate")
    module = ("-pl", ":viewslide-sqray", "-Dsqray.integration=SqrayWindowTest")
    reject(project, "requires SqrayReferenceIT", *options, *module, phase="validate")
    reject(project, "requires SqrayTrialIT", *options, *module,
           profile="trial-sqray", phase="validate")
    reject(project, "requires SqrayTrialIT", *options, "-Dsqray.integration=SqrayReferenceIT",
           profile="trial-sqray,verify-sqray", phase="validate")
    reject(project, "Sqray trial sample missing", *options[:1], profile="trial-sqray", phase="validate")
    reject(project, "Sqray trial reference missing", *options[:2], profile="trial-sqray", phase="validate")
    reject(project, "No executed tests", *options, "-Dtest=*Test")
    reject(project, "No executed tests", *options, "-Dtest=*Test", profile="trial-sqray")
    reject(project, "Local trial cannot qualify", *options)
    reference.write_text("purpose=" + sample.name + "\n")
    reject(project, "Expected purpose=trial", *options, profile="trial-sqray")
    reference.write_text("purpose=trial\nlevels=" + sample.name + "\n")
    reject(project, "Invalid numeric field", *options, profile="trial-sqray")
    reference.write_text("purpose=acceptance\n")
    reject(project, "Missing authorization", *options)
    reference.write_text("purpose=acceptance\nauthorized=true\ndeidentified=false\n")
    reject(project, "Missing deidentification", *options)
    reference.write_text("purpose=acceptance\nauthorized=true\ndeidentified=true\n"
                         "levels=2\ntileWidth=256\ntileHeight=256\n"
                         + "level.0.tile=" + "a" * 64 + "\n")
    reject(project, "Invalid sqray.checkColor", *options, "-Dsqray.checkColor=typo")
    reject(project, "Invalid mppX", *options)
    reference.write_text(reference.read_text() + "mppX=0.25\nmppY=0.25\nobjective=40\n"
                         "level.0.width=2048\nlevel.0.height=1536\nlevel.0.shift=0\n"
                         "level.0.nextTile=" + sample.name + "\n")
    reject(project, "Missing or invalid level.0.nextTile", *options)
    with reference.open("w") as out:
        out.write("purpose=acceptance\nauthorized=true\ndeidentified=true\n"
                  "levels=2\ntileWidth=256\ntileHeight=256\nmppX=0.25\nmppY=0.25\nobjective=40\n")
        for i in range(2):
            prefix = f"level.{i}."
            out.write(f"{prefix}width={2048 >> i}\n{prefix}height={1536 >> i}\n{prefix}shift={i}\n")
            for area in ("tile", "nextTile", "cross", "edge", "interior", "corner"):
                out.write(f"{prefix}{area}=" + "a" * 64 + "\n")
    reject(project, "Missing or invalid color.0.tile.real", *options, "-Dsqray.checkColor=true")
