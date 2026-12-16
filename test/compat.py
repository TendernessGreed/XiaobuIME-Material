"""在桌面 JVM 上运行成品使用的特征定位器。测试样本为临时编译的 DEX，绝不更改原 APK。"""
from pathlib import Path
from tempfile import TemporaryDirectory
from subprocess import run
import os, sys

root = Path(__file__).resolve().parents[1]
sdk = Path(os.environ["ANDROID_HOME"])
jar = sdk / "platforms/android-37.1/android.jar"
d8 = sdk / "build-tools/36.0.0/lib/d8.jar"
bin_dir = Path(os.environ["JAVA_HOME"]) / "bin"
java, javac = bin_dir/"java", bin_dir/"javac"
test = "com.xiaobuIME.material.FinderTest"

sample = '''
package demo.skins;
import android.view.inputmethod.EditorInfo;
public class Engine {
    static boolean mode;
    static EditorInfo info;
    public boolean allows(EditorInfo editor) {
        String name = editor.packageName;
        return name.equals("com.android.contacts") || name.equals("com.android.settings")
            || name.equals("com.oplus.tips");
    }
    public void apply(EditorInfo editor, boolean deferred) {
        System.out.println("applyBlurEnable pkg=");
        mode = allows(editor);
    }
    public void flush(boolean a, boolean b) { mode = allows(info); }
}
'''
with TemporaryDirectory(dir=root/"build") as temp:
    w=Path(temp)
    run([javac,"-encoding","UTF-8","-d",w,root/"src/main/java/com/xiaobuIME/material/MaterialFinder.java",root/"test/FinderTest.java"],check=True)
    def check(p,*args):
        run([java,"-cp",w,test,p,*args],check=True)
    if len(sys.argv)>1:
        check(Path(sys.argv[1]),"D","com.oplus.drs.core.db.a")
    check(root/"build/outputs/apk/release/XiaobuIME-Material-release-unsigned.apk")
    def fixture(n,src,match):
        file=w/"Engine.java"
        file.write_text(src,encoding="utf-8")
        out=w/(n+".zip")
        run([javac,"--release","11","-cp",jar,"-d",w,file],check=True)
        run([java,"-cp",d8,"com.android.tools.r8.D8","--min-api","34","--lib",jar,
             "--output",out,w/"demo/skins/Engine.class"],check=True)
        print(n,flush=True)
        check(out,*(["allows","demo.skins.Engine","fixture"] if match else []))
    fixture("renamed-instance",sample,True)
    quiet=sample.replace('System.out.println("applyBlurEnable pkg=");','')
    fixture("without-log",quiet,True)
    fixture("missing-context",quiet.replace("mode = allows(info);","mode = false;"),False)
    fixture("no-package-field",sample.replace("editor.packageName","editor.toString()"),False)
    fixture("ambiguous",sample.replace("public void apply", "boolean alt(EditorInfo e){return e.packageName!=null;} public void apply")
            .replace("mode = allows(editor);","mode = allows(editor) && alt(editor);"),False)
