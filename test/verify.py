"""只读交叉核验本地宿主和成品，不需要安卓设备。"""
from pathlib import Path
import os, subprocess, struct
from zipfile import ZipFile
from hashlib import sha256
from loguru import logger
from androguard.core.apk import APK
from androguard.core.dex import DEX

logger.remove()
root = Path(__file__).resolve().parents[1]
import sys
out = root / "build/outputs/apk/release/XiaobuIME-Material-release-unsigned.apk"
apk = APK(str(out))
assert apk.get_app_name() == "小布输入法通透材质" and apk.get_package() == "com.xiaobuIME.material"
assert apk.get_main_activity() == "com.xiaobuIME.material.Launcher"
assert set(apk.get_permissions()) == {"com.xiaobuIME.material.STATUS","com.xiaobuIME.material.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
manifest = apk.get_android_manifest_xml()
ns = "{http://schemas.android.com/apk/res/android}"
assert len(manifest.findall(".//activity-alias/intent-filter/category")) == 1
assert any(item.get(ns+"name") == "de.robv.android.xposed.category.MODULE_SETTINGS" for item in manifest.iter("category"))
assert manifest.find("application").get(ns+"description")
assert apk.get_androidversion_name()=="2.1" and int(apk.get_androidversion_code())==2612301
assert manifest.find("application").get(ns+"enableOnBackInvokedCallback")=="true"
assert manifest.find("application/activity").get(ns+"excludeFromRecents")=="false"
aligner=Path(os.environ["ANDROID_HOME"])/"build-tools/36.0.0"/("zipalign.exe" if os.name=="nt" else "zipalign")
subprocess.run([aligner,"-c","-P","16","4",out],check=True)
with ZipFile(out) as z:
    assert z.read(apk.get_app_icon()) == (root/"build/generated/compactRes/mipmap-nodpi/shortcut.png").read_bytes()
    assert z.read("META-INF/xposed/scope.list").decode().split() == ["com.oplus.keyboard"]
    main = z.read("META-INF/xposed/java_init.list").decode().strip()
    dexes=[z.read(n) for n in z.namelist() if n.endswith(".dex")]
    module = DEX(next(d for d in dexes if b"Lcom/xiaobuIME/material/GlassModule;" in d))
    strings = module.get_strings()
    assert {"小布输入法将使用默认材质。","小布输入法将使用通透材质。","模块运行中"} <= set(strings)
    assert not {"通透材质已开启","通透材质已关闭"}.intersection(strings)
    assert {"setMaterialParams","setBlurRadius","自定义键盘样式","自定义按键样式","材质颜色","不透明度","模糊半径"} <= set(strings)
    assert "重置" in strings
    assert not {"全局生效","自定义样式在全部应用中生效。","自定义样式仅在第三方应用中生效。"}.intersection(strings)
    assert {"调试","记录日志","导出日志","清空日志","打开小布输入法应用信息","android.settings.APPLICATION_DETAILS_SETTINGS"} <= set(strings)
    assert any(".log" in t for t in strings)
    assert "最近放行" not in strings
    assert "关闭后，仍可从LSPosed的模块设置进入。" in strings
    assert "桌面图标已隐藏，可从LSPosed的模块设置进入。" in strings
    assert {n.split("/")[1] for n in z.namelist() if n.startswith("lib/") and n.endswith(".so")} == {"arm64-v8a"}
    assert "需关闭LSPosed设置中“强制显示桌面图标”。" in strings
    assert not any("小布输入法通透材质    1." in t for t in strings)
    assert main == "com.xiaobuIME.material.GlassModule"
    assert not any(t in b"".join(dexes) for t in [b"local.xiaobu.material", b"1.9.25.17", b"com.oplus.drs.core.db.a"])
    assert "com.xiaobuIME.material.RESTART" in strings
    assert "smart_corners" in strings and "setCornerRadius" in strings
    assert not any("force-stop" in s or s == "su" or "ROOT 权限" in s for s in strings)
    assert {"killProcess", "myPid", "material_enabled", "启用全局通透材质","开启全局通透材质后可用。"} <= set(strings)
    assert {"智能圆角适配","为全部应用启用原生通透材质。\n移除输入法夜间模式限制及皮肤限制。"} <= set(strings)
    assert {"material_sdk","material_live","material_theme"} <= set(strings)
    native = z.read("lib/arm64-v8a/libxiaobu.so")
    assert native == (root/"build/generated/rust/arm64-v8a/libxiaobu.so").read_bytes()
    assert native[:5] == b"\x7fELF\x02" and int.from_bytes(native[18:20],"little")==183
    assert z.getinfo("lib/arm64-v8a/libxiaobu.so").compress_type == 0
    start=struct.unpack_from("<Q",native,32)[0]
    stride,count=struct.unpack_from("<HH",native,54)
    loads=[p for p in range(start,start+count*stride,stride) if struct.unpack_from("<I",native,p)[0]==1]
    assert loads and all(struct.unpack_from("<Q",native,p+48)[0]>=16384 for p in loads)
    assert z.getinfo("classes.dex").compress_type == 8
    core = module.get_class("Lcom/xiaobuIME/material/NativeCore;")
    methods = {m.get_name() for m in core.get_methods() if "native" in m.get_access_flags_string()}
    assert methods == {"admission","corners","tint","scan","resolve"}
    for name in methods:
        assert ("Java_com_xiaobuIME_material_NativeCore_"+name).encode() in native
    assert any(m.get_name()=="nextDex" and m.get_descriptor()=="()[B"
               for m in module.get_class("Lcom/xiaobuIME/material/MaterialFinder;").get_methods())
    assert all(s in native for s in (b"com.heytap.quicksearchbox",b"com.android.settings",b"com.android.contacts"))
    assert {"com.heytap.quicksearchbox","com.android.contacts",
            "已加入宿主原生模糊应用名单","宿主原生模糊应用名单："} <= set(strings)
    assert {"\n原生名单=","宿主未提供名单候选字段","宿主候选字段不是集合，保留准入覆盖",
            "宿主原生准入为固定判断，无名单集合可修改，保留准入覆盖"} <= set(strings)
    assert not {"一键修复","强制启用通透材质（Beta）","force_material","强制启用",
                "启用通透材质","当模块正常运行但通透材质无法生效时，可尝试开启此选项。可能存在兼容性问题。",
                "当前主题不支持通透材质，请在小布输入法中切换至默认主题。",
                "强制启用后通透材质仍未开启，请在「调试」中开启「记录日志」，复现问题后导出日志并反馈。"}.intersection(strings)
    assert not any(t in b"".join(dexes) for t in [b"force_material",b"material_force"])
    assert "夜间模式未跟随系统，可能影响通透材质。" not in strings and "repair" not in strings
    assert {"依据场景自适应输入法圆角。","悬浮键盘保留原生圆角。","统一样式","亮色模式","暗色模式",
            "按键圆角","横向间距","纵向间距","按键大小","文字颜色","本页所有调节需要重新呼出小布输入法生效。"} <= set(strings)
    assert not {"本页所有条件需要重新呼出小布输入法生效。","需重新呼出小布输入法生效。","需重启小布输入法生效。","材质底色","按键不透明度","按下反馈不透明度","按键文字颜色","黑名单","独立配置","按键布局","文字与符号颜色","普通按键不透明度","功能按键不透明度","使用原生样式，已选参数保留。"} & set(strings)
    assert module.get_class("L"+main.replace(".", "/")+";").get_superclassname() == "Lio/github/libxposed/api/XposedModule;"
    assert not any(c.get_name().startswith("Lio/github/libxposed/") for c in module.get_classes())
    calls = [i.get_output() for m in module.get_encoded_methods()
             if m.get_class_name().startswith("Lcom/xiaobuIME/material/") and m.get_code()
             for i in m.get_instructions() if i.get_name().startswith("invoke")]
    assert not any(t in i for t in ["getLongVersionCode","getTextBeforeCursor","commitText","ClipboardManager","Lcom/oplus/view/ViewRootManager;->setBlurRadius("] for i in calls)
    for target in ("Lcom/itos/coui/switch/SwitchKt;->Switch","Lcom/itos/coui/button/ButtonKt;->Button"):
        assert any(target in i for i in calls),target
    assert any("Lcom/itos/coui/button/ButtonKt;->Button" in i.get_output()
               for m in module.get_encoded_methods()
               if m.get_class_name()=="Lcom/xiaobuIME/material/StatusActivity;" and m.get_name()=="ResetButton" and m.get_code()
               for i in m.get_instructions() if i.get_name().startswith("invoke")), "重置按钮应使用 COUI"
    print(f"Rust ARM64 核心 {len(native):,} 字节，JNI 入口与 16 KB 对齐检查通过")
    print("设置页已直接调用 COUI-Kit 开关和按钮，重置按钮检查通过")
    print("名称、作用域、入口和权限检查通过")

print("APK SHA-256",sha256(out.read_bytes()).hexdigest())
if len(sys.argv)==1:
    sys.exit(0)
host = Path(sys.argv[1])
digest=sha256(host.read_bytes()).hexdigest()
modern=digest=="5155eb19ee98bcfcf380f0ee82dcdf9ce48685c28d6f3d77d7351b67a5f24b65"
assert modern or digest=="eb9122342e5f05f082ee92557c7505b0d06a3bec8bd5af949c658a40c5d516b2"
src=APK(str(host))
assert src.get_package()=="com.oplus.keyboard"
methods = {}
for dex in src.get_all_dex():
  for method in DEX(dex).get_encoded_methods():
    methods[(method.get_class_name(),method.get_name(),method.get_descriptor())] = method
def inspect(owner,name,desc,static=True):
    method = methods[("L"+owner+";", name, desc)]
    assert ("static" in method.get_access_flags_string()) == static
    print(owner,name,desc,hex(method.get_code_off()))
    return "\n".join(i.get_output() for i in method.get_instructions())

editor = "Landroid/view/inputmethod/EditorInfo;"
inspect("com/oplus/keyboard/service/ImeService","onCreate","()V",False)
owner,name=("com/oplus/keyboard/security/d","G") if modern else ("com/oplus/drs/core/db/a","D")
gate = inspect(owner,name,"("+editor+")Z")
assert "packageName" in gate and "com.android.settings" in gate and "mms_keyboard_material_adapted" in gate
caller = "com/oplus/keyboard/input/manager/"+("A" if modern else "v")
if modern:
    view="com/oplus/keyboard/input/view/body/t"
    key="Lcom/oplus/keyboard/base/entity/f;"
    draw=inspect(view,"g","(Landroid/graphics/Canvas; "+key+")V",False)
    assert all(x in draw for x in ("->j(","->e(Landroid/graphics/Canvas;","colorKeyMark","->n("))
    lookup=inspect(view,"j","("+key+" Z)Landroid/graphics/drawable/Drawable;")
    assert all(x in lookup for x in ("bgKeyNormalBlur","bgKeyNormal","bgKeyPressed","bgFuncKeyNormal","bgFuncKeyPressed","bgEnterOtherNormal","bgEnterOtherPressed"))
    inspect("c/a/c/i/obf/L","I","(Lcom/oplus/keyboard/base/enums/KeyboardType; Ljava/lang/String;)Ljava/lang/Integer;")
    inspect(view,"e","(Landroid/graphics/Canvas; Landroid/graphics/drawable/Drawable;)V",False)
apply = inspect(caller,"a","("+editor+" Z)V")
refresh = inspect(caller,"l","(Z Z)V")
for body in (apply,refresh):
    assert "L"+owner+";->"+name+"(" in body
assert "applyBlurEnable pkg=" in apply
assert "Lcom/oplus/keyboard/base/util/f;->c()Z" in inspect("com/oplus/keyboard/base/util/f","b","()Z")
print("宿主接口核验通过")
print("APK SHA-256",sha256(out.read_bytes()).hexdigest())
