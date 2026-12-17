package com.xiaobuIME.material;

final class Policy {
    static final boolean CUSTOM_DEFAULT=true, GLOBAL_DEFAULT=true;
    static final String GLOBAL="style_global";
    // 只控制已启用的材质参数，不改变系统应用的原生材质准入和圆角。
    static boolean styleTarget(String name, boolean global, boolean thirdParty) {
        return name!=null && !name.trim().isEmpty() && !HOST.equals(name)
                && (global || (thirdParty && eligible(name)));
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
    static final String RESTART="com.xiaobuIME.material.RESTART";
    static final boolean SMART_DEFAULT=true;
    static final String FORCE="force_material";
    static int admission(boolean enabled, boolean force, boolean allowed, String name, Boolean system) {
        if(enabled && force && !allowed && name!=null && !name.isEmpty()) return EXTENDED;
        return decide(enabled,allowed,name,system);
    }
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
    static final int WAITING = 0, ORIGINAL = 1, EXTENDED = 2, UNKNOWN = 3, SYSTEM = 4;
    static final int LOADED = 10, SCANNING = 11, FAILED = 12;

    static boolean fresh(long requested, long now) {
        return requested > 0 && now >= requested && now - requested < 2500;
    }

    static boolean replaced(long oldStart, long requested, long newStart) {
        return requested > 0 && newStart > oldStart && newStart >= requested;
    }

    static boolean eligible(String name) {
        return name != null && !name.trim().isEmpty() && !"android".equals(name)
            && !HOST.equals(name) && !"com.android.mms".equals(name);
    }

    // 无法确认来源时保持宿主判断，避免误改系统组件。
    static int decide(boolean enabled, boolean allowed, String name, Boolean system) {
        if (!enabled || allowed || !eligible(name)) return ORIGINAL;
        if (system == null) return UNKNOWN;
        return system ? SYSTEM : EXTENDED;
    }
}
