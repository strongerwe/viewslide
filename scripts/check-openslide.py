"""在隔离工程用占位文件检查 OpenSlide 的试读、验收及报告约束。"""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]


def reject(profile, expected, *args, phase="verify"):
    command = ["./mvnw", "-B", "-ntp", "-P" + profile, *sys.argv[1:], *args,
               "clean", phase]
    run = subprocess.run(command, cwd=project, stdout=subprocess.PIPE,
                         stderr=subprocess.STDOUT, text=True)
    if run.returncode == 0 or expected not in run.stdout:
        print(run.stdout, end="")
        sys.exit(f"Expected failure containing {expected}")
    # Surefire 失败时可能重新输出系统属性。检查整个反应堆，包括先执行的基础模块。
    for report in project.glob("**/target/surefire-reports/*"):
        if report.is_file():
            data = report.read_bytes()
            if any(path.name.encode() in data for path in (library, sample, reference)):
                sys.exit(f"OpenSlide input leaked into {report.relative_to(project)}")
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
    library, sample, reference = [base / name for name in (
        "private-test-library.so", "private-test-slide.svs", "private-test-reference.properties")]
    library.touch()
    sample.touch()
    reference.write_text("purpose=trial\nauthorized=true\ndeidentified=true\n")
    options = [f"-Dopenslide.library={library}", f"-Dopenslide.sample={sample}",
               f"-Dopenslide.reference={reference}"]
    formal, trial = "verify-openslide", "trial-openslide"
    reject(trial, "OpenSlide trial sample missing", *options[:1])
    reject(trial, "OpenSlide trial reference missing", *options[:2])
    reject(formal, "OpenSlide library missing")
    reject(formal, "Authorized OpenSlide sample missing", *options[:1])
    reject(formal, "Independent OpenSlide reference missing", *options[:2])
    reject(formal, "requires ReferenceTest", *options, "-Dopenslide.test=OpenSlideTrialIT")
    reject(formal, "requires ReferenceTest", *options, "-Dopenslide.test=OpenSlideReferenceTest",
           "-pl", ":viewslide-openslide", phase="validate")
    reject(formal + "," + trial, "requires", *options)
    reject(trial, "requires OpenSlideTrialIT", *options, "-Dopenslide.test=ReferenceTest")
    reject(formal, "No executed tests", *options, "-Dtest=*Test,!ReferenceTest,!SyntheticTiffTest")
    reject(trial, "No executed tests", *options, "-Dtest=*Test,!ReferenceTest,!SyntheticTiffTest")
    reject(formal, "Expected purpose=acceptance", *options)
    reference.write_text("purpose=acceptance\n")
    reject(trial, "Expected purpose=trial", *options)
    reject(formal, "Missing authorization", *options)
    reference.write_text("purpose=acceptance\nauthorized=true\ndeidentified=false\n")
    reject(formal, "Missing deidentification", *options)
    reference.write_text("purpose=acceptance\nauthorized=true\ndeidentified=true\nvendor=hamamatsu\n")
    reject(formal, "Expected Aperio SVS", *options)
    reference.write_text("purpose=trial\npurpose=acceptance\nauthorized=true\ndeidentified=true\n")
    reject(formal, "Duplicate reference key", *options)
