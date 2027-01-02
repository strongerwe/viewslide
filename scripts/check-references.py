"""用仓库模板和临时合成字段检查独立预检命令，不需要 Maven、切片或原生库。"""
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CHECK = ROOT / "scripts/java/acceptance/CheckReference.java"
TEMPLATES = ROOT / "docs/acceptance"
SVS = "verify-openslide"
SDPC = "verify-sqray"
PRIVATE = "private-test-marker"


def fill(template, values):
    """只替换空的键值对，实际解析交给 Java Properties。"""
    lines = []
    for line in template.splitlines():
        if line.endswith("=") and not line.startswith("#"):
            line += str(values.pop(line[:-1]))
        lines.append(line)
    if values:
        raise ValueError("Template is missing synthetic fields")
    return "\n".join(lines) + "\n"


def check(profile, text, error=None, *options):
    path = work / (PRIVATE + ".properties")
    path.write_text(text, encoding="utf-8")
    result = subprocess.run(["java", "-cp", str(work), "acceptance.CheckReference",
                             profile, str(path), *options], text=True,
                            stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if any(marker in result.stdout for marker in (str(work), PRIVATE, "a" * 64)):
        raise AssertionError("Preflight echoed a private value or path")
    expected = error or "未读取切片，未执行验收"
    if result.returncode != (1 if error else 0) or expected not in result.stdout:
        raise AssertionError(f"Expected {expected} for {profile}, got {result.stdout}")
    outcomes.append(result.returncode)


with tempfile.TemporaryDirectory() as tmp:
    work = Path(tmp)
    subprocess.run(["javac", "-d", str(work), str(CHECK)], check=True)
    outcomes = []
    svs = (TEMPLATES / "svs.properties.example").read_text(encoding="utf-8")
    sdpc = (TEMPLATES / "sdpc.properties.example").read_text(encoding="utf-8")
    check(SVS, svs, "Missing authorization")
    check(SDPC, sdpc, "Missing authorization")

    declarations = {"authorized": "true", "deidentified": "true"}
    os_fields = dict(declarations, width=2048, height=1536, thumbnail="false", tolerance=0)
    os_fields["edge.rgb"] = "102030"
    sq_fields = dict(declarations, levels=2, tileWidth=256, tileHeight=256,
                     mppX=0.25, mppY=0.25, objective=40)
    for i in range(2):
        size = {"width": 2048 >> i, "height": 1536 >> i}
        for name, value in dict(size, x=123, y=321, span=1 << i, rgb="11AABB").items():
            os_fields[f"level{i}.{name}"] = value
        for name, value in size.items():
            sq_fields[f"level.{i}.{name}"] = value
        for area in ("tile", "nextTile", "cross", "edge", "interior", "corner"):
            sq_fields[f"level.{i}.{area}"] = "a" * 64
        for area in ("tile", "cross", "interior"):
            sq_fields[f"color.{i}.{area}.real"] = "b" * 64
            sq_fields[f"color.{i}.{area}.gorgeous"] = "c" * 64
    sq_fields["level.1.shift"] = 1
    svs, sdpc = fill(svs, os_fields), fill(sdpc, sq_fields)
    for profile, valid in ((SVS, svs), (SDPC, sdpc)):
        check(profile, valid)
        trial = profile.replace("verify", "trial")
        read_only = valid.replace("purpose=acceptance", "purpose=trial")
        check(trial, read_only)
        check(trial, valid, "Expected purpose=trial")
        check(profile, read_only, "Expected purpose=acceptance")
        check(profile, valid.replace("deidentified=true", "deidentified=false"),
              "Missing deidentification")
        check(profile, valid + r"pur\u0070ose=trial", "Duplicate reference key")
        check(profile, valid + r"note=\uZZZZ", "Cannot read reference file")
    check("unknown", svs, "Unknown reference profile")
    check("trial-openslide", svs.replace("purpose=acceptance", "purpose=trial")
          .replace("vendor=aperio", "vendor=hamamatsu"))
    check(SVS, svs, "Invalid color option", "--color")
    check(SDPC, sdpc, "Invalid color option", "--colour")
    for original, bad, expected in (
            ("vendor=aperio", "vendor=hamamatsu", "Expected Aperio SVS"),
            ("level1.span=2", "level1.span=1", "level1.span"),
            ("level1.x=123", "level1.x=2047", "level1.x"),
            ("edge.rgb=102030", "edge.rgb=" + PRIVATE, "edge.rgb"),
            ("tolerance=0", "tolerance=5", "tolerance")):
        check(SVS, svs.replace(original, bad), expected)

    check(SDPC, sdpc, None, "--color")
    check("trial-sqray", sdpc.replace("purpose=acceptance", "purpose=trial"), None, "--color")
    third = sdpc[sdpc.index("level.1.width="):].replace(".1.", ".2.")
    third = third.replace("width=1024", "width=512").replace("height=768", "height=512")
    third = third.replace("shift=1", "shift=2")
    three_levels = sdpc.replace("levels=2", "levels=3").replace("height=1536", "height=2048")
    three_levels = three_levels.replace("height=768", "height=1024") + third
    check(SDPC, three_levels, None, "--color")
    check(SDPC, three_levels.replace("levels=3", "levels=2"), "outside declared levels")
    check(SDPC, sdpc.replace("width=2048", "width=2049"), "DZI corner")
    basic = "\n".join(line for line in sdpc.splitlines() if not line.startswith("color."))
    check(SDPC, basic)
    check(SDPC, basic, "color.0.tile.real", "--color")
    check(SDPC, sdpc.replace("c" * 64, "b" * 64), "distinguishable", "--color")
    check(SDPC, sdpc.replace("color.1.interior.real=", "color.1.interior.real=0"),
          "color.1.interior.real", "--color")
    for original, bad, expected in (
            ("levels=2", "levels=1", "levels"),
            ("levels=2", "levels=3", "level.2.width"),
            ("tileWidth=256", "tileWidth=127", "tileWidth"),
            ("tileHeight=256", "tileHeight=1024", "grid too small"),
            ("tileHeight=256", "tileHeight=2147483647", "BGRA"),
            ("objective=40", "objective=0", "objective"),
            ("mppX=0.25", "mppX=NaN", "mppX"),
            ("mppY=0.25", "mppY=Infinity", "mppY"),
            ("level.0.shift=0", "level.0.shift=1", "level.0.shift"),
            ("level.1.shift=1", "level.1.shift=0", "level.1.shift"),
            ("level.1.shift=1", "level.1.shift=64", "level.1.shift"),
            ("level.1.width=1024", "level.1.width=1025", "geometry"),
            ("level.0.tile=", "level.0.tile=" + PRIVATE, "level.0.tile"),
            ("level.1.corner=", "unused=", "level.1.corner")):
        check(SDPC, sdpc.replace(original, bad), expected)
    print(f"参考预检通过，合成清单 {outcomes.count(0)} 项，预期拒绝 {outcomes.count(1)} 项")
