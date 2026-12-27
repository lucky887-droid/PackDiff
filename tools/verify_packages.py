"""Verify our own freshly built archives and launch them on generated inputs."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
DIST = ROOT / "build/distributions"
VERSION = (ROOT / "src/main/resources/packdiff.version").read_text().strip()
PIN = json.loads((ROOT / "tools/temurin.json").read_text())
ANTLR = "3db1fb3ee79a4b4f9918fc4d0f6133bf18a3cf787f126cd22f8aa9b862281c0c"


def require(condition, reason):
    if not condition:
        raise RuntimeError(reason)


def sha(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def docs(folder):
    for name in ("LICENSE", "README.md", "THIRD-PARTY.md", "CHANGELOG.md", "SECURITY.md",
                 "CONTRIBUTING.md", "docs/USAGE.md", "docs/RUNTIME.md", "docs/third-party/Apache-2.0.txt"):
        require(sha(folder / name) == sha(ROOT / name), "Wrong or missing notice/document " + name)
    require(sha(folder / "docs/third-party/ANTLR-4.13.2.txt") == ANTLR, "ANTLR notice mismatch")
    for file in folder.rglob("*.md"):
        if "runtime" in file.relative_to(folder).parts:
            continue
        for link in re.findall(r'\]\(([^)]+)\)', file.read_text(encoding="utf-8")):
            if not link.startswith(("https://", "http://", "#")):
                require((file.parent / link.split("#")[0]).is_file(), f"{file.name} missing link {link}")


def windows_image(folder):
    image = ROOT / "build/portable/PackDiff"
    files = {p.relative_to(image) for p in image.rglob("*") if p.is_file()}
    extracted = {p.relative_to(folder) for p in folder.rglob("*") if p.is_file()}
    require(files == extracted and Path("app/.jpackage.xml") in files, "Portable payload mismatch")
    for path in files:
        require(sha(folder / path) == sha(image / path), f"Different bytes in {path}")
    runtime = folder / "runtime"
    require(json.loads((runtime / "temurin.json").read_text()) == PIN, "Runtime pin mismatch")
    jdk = Path(os.environ["JAVA_HOME"])
    for name, source in (("build-jdk-release.txt", "release"), ("NOTICE", "NOTICE")):
        require(sha(runtime / name) == sha(jdk / source), f"Missing provenance {name}")
    modules = re.search(r'MODULES="(.+)"', (runtime / "release").read_text()).group(1).split()
    for module in modules:
        for original in (jdk / "legal" / module).rglob("*"):
            if original.is_file():
                require(sha(original) == sha(runtime / original.relative_to(jdk)), f"Missing notice {original.name}")
    require((runtime / "legal/java.base/LICENSE").is_file(), "Missing base license")
    require(sha(DIST / PIN["source"]) == PIN["sourceSha256"], "Corresponding source mismatch")
    require(sha(DIST / PIN["buildScripts"]) == PIN["buildScriptsSha256"], "Build scripts mismatch")
    print(f"Portable payload: {len(files)} files, {len(modules)} modules")


def check(temp, portable):
    name = f"PackDiff-{VERSION}-windows-x64" if portable else f"packdiff-{VERSION}"
    dest = temp / name
    with zipfile.ZipFile(DIST / (name + ".zip")) as archive:
        require(archive.testzip() is None, "CRC failure")
        require(len(set(archive.namelist())) == len(archive.infolist()), "Duplicate entry")
        if not portable:
            require(archive.getinfo(name + "/bin/packdiff").external_attr >> 16 & 0o111, "Unix mode")
        archive.extractall(dest)
    folder = dest / ("PackDiff" if portable else name)
    docs(folder)
    env = os.environ.copy()
    if portable:
        windows_image(folder)
        launcher = folder / "packdiff-cli.exe"
        env.pop("JAVA_HOME", None)
        env["PATH"] = str(Path(env.get("SystemRoot", "C:/Windows")) / "System32")
    else:
        launcher = folder / "bin" / ("packdiff.bat" if os.name == "nt" else "packdiff")
        if os.name != "nt":
            launcher.chmod(0o755)

    def run(code, *args):
        result = subprocess.run([str(launcher), *args], env=env, capture_output=True, cwd=dest, timeout=45)
        require(result.returncode == code, (args, result.returncode, result.stderr[:300]))
        return result.stdout

    require(f"PackDiff {VERSION} ".encode() in run(0, "--help"), "Version mismatch")
    for i, side in enumerate(("before", "after")):
        mods = dest / side / "mods"
        (mods / "config").mkdir(parents=True)
        (mods / "config/settings.txt").write_text("private")
        with zipfile.ZipFile(mods / "fixture.jar", "w") as jar:
            jar.writestr(zipfile.ZipInfo("fabric.mod.json"), json.dumps({"id": "example", "version": str(i+1)}))
        with zipfile.ZipFile(mods / "forge.jar", "w") as jar:
            jar.writestr(zipfile.ZipInfo("META-INF/mods.toml"), "[[mods]]\nmodId='test_id'\nversion='${file.release}'\n"
                         f"[properties]\nrelease='4.5.{i}'")
    pair = ("before/mods", "after/mods", "--check")
    require(b"ambiguous" in subprocess.run([str(launcher), *pair], cwd=dest, env=env,
            capture_output=True, timeout=45).stderr, "Missing scope diagnostic")
    run(2, *pair)
    result = run(1, *pair, "--scope", "mods", "--json")
    require(run(1, "before", "after", "--json", "--check") == result, "Scope mismatch")
    report = json.loads(result)
    require([r["status"] for r in report["changes"]] == ["UPDATED", "UPDATED"], "Missed update")
    require(not report["warnings"] and b"private" not in result, "Unexpected warning or private content")
    for row in report["changes"]:
        for side in ("before", "after"):
            item = row[side]
            require(sha(dest / side / item["file"]) == item["sha256"], "Wrong fingerprint")
    run(0, "before", "after", "--output", "changes.md")
    run(2, "before", "before", "--output", "changes.md")
    require("Updated (2)" in (dest / "changes.md").read_text(encoding="utf-8"), "Overwrite or Markdown error")
    for i, side in enumerate(("before", "after")):
        mods = dest / side / "mods"
        with zipfile.ZipFile(mods / "forge.jar", "w") as jar:
            jar.writestr(zipfile.ZipInfo("META-INF/mods.toml"),
                         "[[mods]]\nmodId='test_id'\nversion='1.0-$${file.release}'\n"
                         f"[properties]\nrelease='{i}'")
    (dest / "after/mods/ignored\u200b").mkdir()
    changes = json.loads(run(1, *pair, "--scope", "mods", "--json"))["changes"]
    require(len(changes) == 2, "Unexpected inventory")
    forge = next(c for c in changes if c["before"]["id"] == "test_id")
    require(forge["status"] == "REPACKED" and all(forge[s]["version"] == "1.0-${file.release}"
            for s in ("before", "after")), "Escaped version mismatch")
    print(name, "verified", sha(DIST / (name + ".zip")))
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--windows", action="store_true")
    with tempfile.TemporaryDirectory(dir=ROOT / "build") as tmp:
        normal = check(Path(tmp), False)
        if parser.parse_args().windows:
            require(normal == check(Path(tmp), True), "Launchers disagree")
