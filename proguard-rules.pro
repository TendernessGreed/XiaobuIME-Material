# 入口由 LSPosed 按 java_init.list 加载。
-dontwarn io.github.libxposed.annotation.**
-keep,allowoptimization public class com.xiaobuIME.material.GlassModule {
    public <init>();
    public void onPackageReady(...);
}
-keep class com.xiaobuIME.material.NativeCore { native <methods>; }
-keepclassmembers class com.xiaobuIME.material.MaterialFinder { private byte[] nextDex(); }

# 保留成品检查所用的调用边界，其他组件由 R8 裁剪。
-keepclassmembers class com.xiaobuIME.material.StatusActivity { private void ResetButton(...); }
-keep,allowshrinking class com.itos.coui.button.ButtonKt { public static void Button*(...); }
-keep,allowshrinking class com.itos.coui.switch.SwitchKt { public static void Switch(...); }
-keepnames class com.xiaobuIME.material.**
