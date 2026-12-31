"""Build a signed APK with JDK 17 and the standard Android SDK tools."""
import argparse
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SDK = Path(os.environ["ANDROID_HOME"])
TOOLS = SDK / "build-tools" / "36.0.0"
ANDROID = SDK / "platforms" / "android-36" / "android.jar"
JDK = Path(os.environ["JAVA_HOME"]) / "bin"


def run(executable, *args):
    subprocess.run([str(executable), *map(str, args)], check=True)


def binary(directory, name):
    if os.name == "nt":
        name += ".bat" if name == "apksigner" else ".exe"
    return directory / name


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--template", type=Path, help="Embed a workbook in a private local APK")
    template = parser.parse_args().template
    version = (ROOT / "version.txt").read_text().strip()
    if not re.fullmatch(r"(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})", version):
        sys.exit("Use major.minor.patch, each between 0 and 999.")
    major, minor, patch = map(int, version.split("."))
    code = major * 1000000 + minor * 1000 + patch
    if code < 1:
        sys.exit("Version must be greater than 0.0.0")
    out = ROOT / "build"
    out.mkdir(exist_ok=True)
    apk = out / ("DuelShippingForms-Taiwan.apk" if template else "DuelShippingForms.apk")
    keystore = Path(os.environ["SIGNING_KEYSTORE"]).resolve(strict=True)
    with tempfile.TemporaryDirectory(dir=out) as tmp:
        t = Path(tmp)
        classes = t / "classes"
        classes.mkdir()
        aapt = binary(TOOLS, "aapt2")
        run(aapt, "compile", "--dir", ROOT / "res", "-o", t / "res.zip")
        run(aapt, "link", "-I", ANDROID, "--manifest", ROOT / "AndroidManifest.xml",
            "--min-sdk-version", 26, "--target-sdk-version", 34, "--version-name", version,
            "--version-code", code, "-o", t / "unsigned.apk", t / "res.zip")
        run(binary(JDK, "javac"), "-encoding", "UTF-8", "-source", "8", "-target", "8",
            "-bootclasspath", os.pathsep.join(map(str,[ANDROID,TOOLS/"core-lambda-stubs.jar"])),
            "-d", classes, *sorted((ROOT / "src").rglob("*.java")))
        run(binary(JDK, "jar"), "cf", t / "classes.jar", "-C", classes, ".")
        run(binary(JDK, "java"), "-cp", TOOLS / "lib" / "d8.jar", "com.android.tools.r8.D8",
            "--min-api", 26, "--lib", ANDROID, "--output", t, t / "classes.jar")
        with zipfile.ZipFile(t / "unsigned.apk", "a") as z:
            z.write(t / "classes.dex", "classes.dex", compress_type=zipfile.ZIP_DEFLATED)
            z.write(ROOT / "assets" / "default-taiwan.xlsx", "assets/default-taiwan.xlsx")
            if template:
                z.write(template, "assets/taiwan.xlsx", compress_type=zipfile.ZIP_STORED)
        run(binary(TOOLS, "zipalign"), "-f", "4", t / "unsigned.apk", t / "aligned.apk")
        signer = binary(TOOLS, "apksigner")
        run(signer, "sign", "--ks", keystore, "--ks-key-alias", "shipping",
            "--ks-pass", "env:SIGNING_PASSWORD", "--out", t / "signed.apk", t / "aligned.apk")
        run(signer, "verify", "--verbose", t / "signed.apk")
        (t / "signed.apk").replace(apk)
    print(apk)


if __name__ == "__main__":
    main()
