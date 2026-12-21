"""构建 ARM64 发布库，或构建供桌面 JVM 测试的同源 JNI 库。"""
import os
from pathlib import Path
import platform
import shutil
import subprocess
import sys

here = Path(__file__).resolve().parent
target = here / "target"
android = "aarch64-linux-android"

def cargo(*args):
    subprocess.run(["cargo", *args, "--locked", "--target-dir", target], cwd=here, check=True)

def build_android():
    sdk = Path(os.environ.get("ANDROID_HOME", os.environ.get("ANDROID_SDK_ROOT", "")))
    ndk = Path(os.environ.get("ANDROID_NDK_HOME") or sdk / "ndk" / "28.2.13676358")
    host = {"Windows": "windows", "Linux": "linux", "Darwin": "darwin"}[platform.system()]
    suffix = ".cmd" if host == "windows" else ""
    clang = ndk / "toolchains/llvm/prebuilt" / (host+"-x86_64") / "bin" / (android+"34-clang"+suffix)
    if not clang.is_file():
        raise SystemExit(f"未找到 {clang}，请设置 ANDROID_NDK_HOME")
    os.environ["CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"] = str(clang.resolve())
    os.environ["CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS"] = "-C link-arg=-Wl,-z,max-page-size=16384"
    cargo("build", "--release", "--target", android)
    out = here.parent / "build/generated/rust/arm64-v8a"
    out.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(target / android / "release/libxiaobu.so", out / "libxiaobu.so")

if __name__ == "__main__":
    if sys.argv[1:] == ["host"]:
        cargo("test")
        cargo("build", "--release")
    else:
        build_android()
