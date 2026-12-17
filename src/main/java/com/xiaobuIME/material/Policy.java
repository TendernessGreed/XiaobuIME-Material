package com.xiaobuIME.material;

final class Policy {
    static final boolean CUSTOM_DEFAULT=true, GLOBAL_DEFAULT=true;
    static final String GLOBAL="style_global";
    // 只控制已启用的材质参数，不改变系统应用的原生材质准入和圆角。
    static boolean styleTarget(String name, boolean global, boolean thirdParty) {
        return name!=null && !name.trim().isEmpty() && !HOST.equals(name)
                && (global || (thirdParty && adaptiveScope(name)));
    }
    static final String CUSTOM="custom_style", RGB="style_rgb", ALPHA="style_alpha", BLUR="style_radius";
    static int range(int value,int max) {
        return value>=0 && value<=max ? value : -1;
    }
    // 复制后仅覆写选中的分量，负值表示跟随原生主题。
    static float[] tint(float[] rgba,int rgb,int alpha) {
        float[] out=rgba.clone();
        if (rgb>=0) {
            out[0]=((rgb>>16)&255)/255f;
            out[1]=((rgb>>8)&255)/255f;
            out[2]=(rgb&255)/255f;
        }
        if (alpha>=0) out[3]=alpha/100f;
        return out;
    }
    static final String ENABLED="material_enabled";
    static final boolean ENABLED_DEFAULT=true;
    static final java.util.List<String> ALLOWLIST_MARKERS=java.util.Arrays.asList(
            "com.heytap.quicksearchbox","com.android.settings","com.android.contacts");
    static final String RESTART="com.xiaobuIME.material.RESTART";
    static final boolean SMART_DEFAULT=true;
    // 单一开关合并原强制范围的准入策略，不再按应用来源或包名白名单筛选。
    static int admission(boolean enabled, Boolean original, String name) {
        if(enabled && Boolean.FALSE.equals(original) && packageName(name)) return EXTENDED;
        return ORIGINAL;
    }
    static boolean packageName(String name) { return name!=null && !name.trim().isEmpty(); }
    static boolean isNativeAllowlist(java.util.Collection<?> list) {
        if(list==null) return false;
        for(String marker:ALLOWLIST_MARKERS) if(list.contains(marker)) return true;
        return false;
    }
    // 诊断读取宿主原值时跳过覆盖；关闭总开关时所有材质条件保持原样。
    static boolean materialOverride(boolean enabled, boolean readingRaw) { return enabled && !readingRaw; }
    static int materialSdk(int value) { return value<40 ? 40 : value; }
    static final String SMART="smart_corners";
    static final String MODULE = "com.xiaobuIME.material";
    // 设置页只有测试框，使用独立的圆角对照策略。
    static int editorCorners(String pkg, boolean enabled, boolean smart, boolean thirdParty, int action, boolean multiline) {
        if (enabled && thirdParty && MODULE.equals(pkg)) return smart ? -1 : 0;
        return corners(enabled,smart,thirdParty,action,multiline);
    }
    // 返回 dp。负数保留原生值，零代表直角。先判断动作，再判断多行标记。
    static int corners(boolean enabled, boolean smart, boolean thirdParty, int action, boolean multiline) {
        if (!enabled || !thirdParty) return -1;
        if (!smart) return 0;
        if (action==3) return -1;
        if (action==4) return 0;
        return multiline ? 12 : 0;
    }
    static final String HOST = "com.oplus.keyboard";
    static final String ACTION = "com.xiaobuIME.material.QUERY";
    static final String PERMISSION = "com.xiaobuIME.material.STATUS";
    static final String SYNC = "com.xiaobuIME.material.SYNC";
    static final int WAITING = 0, ORIGINAL = 1, EXTENDED = 2;
    static final int LOADED = 10, SCANNING = 11, FAILED = 12;

    static boolean fresh(long requested, long now) {
        return requested > 0 && now >= requested && now - requested < 2500;
    }

    static boolean replaced(long oldStart, long requested, long newStart) {
        return requested > 0 && newStart > oldStart && newStart >= requested;
    }

    // 仅用于智能圆角与非全局自定义样式的适用范围，不再限制材质应用准入。
    static boolean adaptiveScope(String name) {
        return name != null && !name.trim().isEmpty() && !"android".equals(name)
            && !HOST.equals(name) && !"com.android.mms".equals(name);
    }
}
