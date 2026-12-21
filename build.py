"""使用 Gradle 编译 Compose 界面，并用本地专用密钥签名。"""
from pathlib import Path
import sys, hashlib, os, shutil, subprocess, zipfile, tempfile

root = Path(__file__).resolve().parent
os.chdir(root)
build = root / "build"
ext = ".exe" if os.name == "nt" else ""
jdk = Path(os.environ["JAVA_HOME"]) / "bin"
sdk = Path(os.environ["ANDROID_HOME"])
bt = sdk / "build-tools/36.0.0"
java = jdk / ("java"+ext)
signer = [java, "-jar", bt / "lib/apksigner.jar"]
import argparse
parser = argparse.ArgumentParser()
parser.add_argument("--sign",action="store_true",help="使用本机私钥签名")
options = parser.parse_args()
gradle = root/("gradlew.bat" if ext else "gradlew")
out = build / "XiaobuIME-Material-v2.0-arm64-v8a.apk"
def run(*args):
    subprocess.run(list(map(str,args)),check=True)

os.environ["PYTHON"] = sys.executable
run(gradle,"assembleRelease")
run(sys.executable, "native/build.py", "host")
with tempfile.TemporaryDirectory(dir=build) as work:
    w = Path(work)
    run(jdk/("javac"+ext),"-encoding","UTF-8","-d",w,"src/main/java/com/xiaobuIME/material/Policy.java",
        "src/main/java/com/xiaobuIME/material/MaterialFinder.java","src/main/java/com/xiaobuIME/material/NativeCore.java","test/PolicyTest.java")
    run(java,"-Xcheck:jni","-Djava.library.path="+str(root/"native/target/release"),"-cp",w,"com.xiaobuIME.material.PolicyTest")
    sources=root/"src/main/java/com/xiaobuIME/material"
    run(jdk/("javac"+ext),"-encoding","UTF-8","-d",w,sources/"LogStore.java",sources/"LspImport.java","test/LogTest.java")
    run(java,"-cp",w,"com.xiaobuIME.material.LogTest")
    unsigned=build/"outputs/apk/release/XiaobuIME-Material-release-unsigned.apk"
    if not options.sign:
        print(unsigned)
        raise SystemExit(0)
    # 只使用已有的本机密钥，避免意外生成不同签名。
    keys = Path(os.getenv("XIAOBU_KEY_DIR",Path(os.getenv("LOCALAPPDATA", Path.home())) / "XiaobuMaterial"))
    key, password = keys/"material.p12",keys/"store.pass"
    if not (key.is_file() and password.is_file()):
        raise RuntimeError("签名文件不完整，请先恢复本地密钥与密码文件。")
    signed = w/"signed.apk"
    run(*signer,"sign","--ks",key,"--ks-pass","file:"+str(password),"--v4-signing-enabled","false",
        "--out",signed,unsigned)
    run(*signer,"verify","--verbose","--print-certs",signed)
    run(bt/("zipalign"+ext),"-c","-P","16","4",signed)
    with zipfile.ZipFile(signed) as z:
        assert z.testzip() is None
        assert {n.split("/")[1] for n in z.namelist() if n.startswith("lib/") and n.endswith(".so")} == {"arm64-v8a"}
        assert z.read("META-INF/xposed/scope.list").strip() == b"com.oplus.keyboard"
        assert any(z.read(n)==Path("build/generated/compactRes/mipmap-nodpi/shortcut.png").read_bytes()
                   for n in z.namelist() if n.endswith(".png"))
        assert z.read("lib/arm64-v8a/libxiaobu.so")==Path("build/generated/rust/arm64-v8a/libxiaobu.so").read_bytes()
        dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
        for name in ("com/xiaobuIME/material/GlassModule","com/xiaobuIME/material/StatusActivity",
                     "com/itos/coui/switch/SwitchKt","com/itos/coui/button/ButtonKt"):
            assert ("L"+name+";").encode() in dex, name
    shutil.copyfile(signed,out)
print(out.name,hashlib.sha256(out.read_bytes()).hexdigest())
