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
    run([javac,"-encoding","UTF-8","-d",w,root/"src/main/java/com/xiaobuIME/material/MaterialFinder.java",root/"src/main/java/com/xiaobuIME/material/NativeCore.java",root/"test/FinderTest.java"],check=True)
    def check(p,*args):
        run([java,"-Xcheck:jni","-Djava.library.path="+str(root/"native/target/release"),"-cp",w,test,p,*args],check=True)
    if len(sys.argv)>1:
        from hashlib import sha256
        host=Path(sys.argv[1])
        if sha256(host.read_bytes()).hexdigest()=="5155eb19ee98bcfcf380f0ee82dcdf9ce48685c28d6f3d77d7351b67a5f24b65":
            check(host,"G","com.oplus.keyboard.security.d")
        else:
            check(host,"D","com.oplus.drs.core.db.a")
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
    # 多 DEX 样本将材质调用方与准入判断拆开，同时验证字段、主题读取与圆角接口。
    from zipfile import ZipFile
    engine=sample.replace("public void apply", "static Object list; public void apply").replace(
        'System.out.println("applyBlurEnable pkg=");',
        'System.out.println("applyBlurEnable pkg="); System.out.println(" blurApp="); System.out.println(list);')
    engine=engine.replace("public boolean allows", "public static boolean allows")
    split=engine.index("    public static boolean allows")
    end=engine.index("    static Object list;")
    engine=(engine[:split]+engine[end:]).replace("allows(","Gate.allows(").rstrip()[:-1]+"""
        static boolean enabled;
        static Engine prop;
        boolean getValue(){return enabled;}
        static boolean theme(){
            System.out.println("key_day_night_mode");
            System.out.println("MODE_FOLLOW_SYS");
            return enabled;
        }
        static boolean read(){return enabled && prop.getValue() && theme();}
        com.oplus.view.ViewRootManager root;
        void getKbBackgroundView(){}
        void corners(){
            getKbBackgroundView();
            root.setCornerRadius();
            new Edge(null,true,1f,2f,3f,4f);
        }
        void style(){
            root.setBlurParams();
            root.setBlurRadius();
            root.getBackgroundBlurDrawable();
        }
    }
    class Edge { Edge(android.view.ViewGroup v, boolean z, float a, float b, float c, float d){} }
    class Gate {
    """+engine[split:end]+"}"
    stub=w/"ViewRootManager.java"
    stub.write_text("""package com.oplus.view;
        public class ViewRootManager {
            public void setCornerRadius(){} public void setBlurParams(){}
            public void setBlurRadius(){} public void getBackgroundBlurDrawable(){}
        }""",encoding="utf-8")
    (w/"Engine.java").write_text(engine,encoding="utf-8")
    run([javac,"--release","11","-cp",jar,"-d",w,w/"Engine.java",stub],check=True)
    out=w/"multi.zip"
    with ZipFile(out,"w") as combined:
        for name,entry in (("Engine","classes.dex"),("Gate","classes2.dex")):
            part=w/(name+".zip")
            run([java,"-cp",d8,"com.android.tools.r8.D8","--min-api","34","--lib",jar,
                 "--output",part,w/("demo/skins/"+name+".class")],check=True)
            with ZipFile(part) as src:
                combined.writestr(entry,src.read("classes.dex"))
    check(out,"allows","demo.skins.Gate","full")
    with ZipFile(w/"invalid.zip","w") as broken:
        broken.writestr("classes.dex",bytes(112))
    check(w/"invalid.zip","invalid")
