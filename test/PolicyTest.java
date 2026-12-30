package com.xiaobuIME.material;

public final class PolicyTest {
    public static void main(String[] args) {
        // JNI 参数顺序与宿主保持一致，区分 0 与沿用原生的 -1。
        int[] profile=new int[57];
        java.util.Arrays.fill(profile,-1);
        int[] input={2,1,1,1,1,1,3,0,0,0,1,-1,-1,20,12,0,0,-1};
        System.arraycopy(input,0,profile,0,input.length);
        profile[44]=0xffeeaa;
        profile[45]=0;
        profile[46]=145;
        profile[47]=50;
        NativeCore.resolve(profile);
        if(profile[0]!=0xffeeaa || profile[1]!=0 || profile[2]!=145 || profile[3]!=128 || profile[13]!=20 || profile[15]!=1000 || profile[16]!=0)
            throw new AssertionError("键盘或按键夜间参数错误");
        int admissionCases=0;
        for (String name : new String[]{"com.android.settings","com.demo",Policy.HOST,"android",
                "com.android.mms","com.oplus.notes"," com.example.padded "}) {
            if (Policy.admission(true,false,name)!=Policy.EXTENDED
                    || Policy.admission(true,true,name)!=Policy.ORIGINAL
                    || Policy.admission(false,false,name)!=Policy.ORIGINAL
                    || Policy.admission(false,true,name)!=Policy.ORIGINAL)
                throw new AssertionError("全局材质准入策略错误: "+name);
            admissionCases++;
        }
        for (String name : new String[]{null,""," ","\t"}) {
            if (Policy.admission(true,false,name)!=Policy.ORIGINAL
                    || Policy.admission(true,true,name)!=Policy.ORIGINAL)
                throw new AssertionError("无效包名不应被放行");
            admissionCases++;
        }
        if (Policy.admission(true,null,"com.demo")!=Policy.ORIGINAL
                || Policy.admission(false,null,"com.demo")!=Policy.ORIGINAL)
            throw new AssertionError("宿主原结果不是 Boolean.FALSE 时应沿用原结果");
        java.util.Set<String> allowlist=new java.util.HashSet<>(Policy.ALLOWLIST_MARKERS);
        if (!Policy.isNativeAllowlist(allowlist) || !Policy.packageName("com.demo")
                || Policy.packageName(null) || Policy.packageName(" \t"))
            throw new AssertionError("原生模糊应用名单识别错误");
        for (String name : Policy.ALLOWLIST_MARKERS) {
            java.util.Set<String> single=new java.util.HashSet<>();
            single.add("com.example.unrelated");
            single.add(name);
            if (!Policy.isNativeAllowlist(single)) throw new AssertionError("原生模糊应用名单应接受任一基准包名: "+name);
        }
        if (Policy.isNativeAllowlist(null) || Policy.isNativeAllowlist(new java.util.HashSet<String>())
                || Policy.isNativeAllowlist(java.util.Arrays.asList("com.example.unrelated"))
                || Policy.isNativeAllowlist(java.util.Arrays.asList("com.android.settings")))
            throw new AssertionError("缺少基准包名的集合不应匹配");
        if (!Policy.materialOverride(true,false) || Policy.materialOverride(true,true)
                || Policy.materialOverride(false,false) || Policy.materialOverride(false,true))
            throw new AssertionError("全局覆盖开关或原生诊断读取错误");
        if (!Policy.ENABLED_DEFAULT) throw new AssertionError("全局通透材质应默认开启");
        MaterialFinder.FieldRef field=new MaterialFinder.FieldRef("Lcom/oplus/keyboard/base/util/f;","a","Ljava/lang/Object;");
        if (!"com.oplus.keyboard.base.util.f".equals(field.owner) || !"a".equals(field.name)
                || !"Ljava/lang/Object;".equals(field.type))
            throw new AssertionError("名单字段引用应剥离类型描述符并保留字段类型");
        MaterialFinder.FieldRef plain=new MaterialFinder.FieldRef("java.lang.Boolean","TRUE","Ljava/lang/Boolean;");
        if (!"java.lang.Boolean".equals(plain.owner)) throw new AssertionError("非描述符类名应原样保留");
        for (int value : new int[]{-1,0,39})
            if (Policy.materialSdk(value)!=40) throw new AssertionError("低版本 Oplus SDK 应按 40 继续");
        for (int value : new int[]{40,41,100})
            if (Policy.materialSdk(value)!=value) throw new AssertionError("不低于 40 的 Oplus SDK 应保持原值");
        if (!Policy.CUSTOM_DEFAULT) throw new AssertionError("自定义样式应默认开启");
        if (!Policy.SMART_DEFAULT) throw new AssertionError("智能圆角应默认开启");
        for (String name : new String[]{"com.example.chat","com.oplus.notes","com.android.mms","android",Policy.MODULE})
            if (!Policy.styleTarget(name)) throw new AssertionError("样式未覆盖 "+name);
        for (String name : new String[]{Policy.HOST,null,""," "})
            if (Policy.styleTarget(name)) throw new AssertionError("样式错误覆盖 "+name);
        if (!Policy.fresh(100,2599) || Policy.fresh(100,2600) || Policy.fresh(0,10)
                || Policy.fresh(200,100)) throw new AssertionError("请求有效期");
        if (!Policy.replaced(50,100,120) || Policy.replaced(50,100,50)
                || Policy.replaced(50,100,99) || Policy.replaced(0,0,200))
            throw new AssertionError("进程重启判断");
        for (int action=0;action<=7;action++) {
            for (boolean multi:new boolean[]{false,true}) {
                if (Policy.editorCorners(Policy.MODULE,true,true,true,action,multi)!=-1 ||
                    Policy.editorCorners(Policy.MODULE,true,false,true,action,multi)!=0 ||
                    Policy.editorCorners(Policy.MODULE,false,true,true,action,multi)!=-1 ||
                    Policy.editorCorners("com.example.chat",true,false,true,action,multi)!=0)
                    throw new AssertionError("测试框圆角错误");
                if (Policy.corners(false,true,true,action,multi)!=-1 ||
                    Policy.corners(false,false,true,action,multi)!=-1 ||
                    Policy.corners(true,false,true,action,multi)!=0 ||
                    Policy.corners(true,true,false,action,multi)!=-1 ||
                    Policy.corners(true,false,false,action,multi)!=-1 ||
                    Policy.corners(true,true,true,action,multi)!=(action==3?-1:action==4?0:multi?12:0))
                    throw new AssertionError("圆角策略错误");
            }
        }
        float[] origin={0.25f,0.5f,1f,0.6f};
        if (!java.util.Arrays.equals(origin,Policy.tint(origin,-1,-1))
            || !java.util.Arrays.equals(new float[]{1f,0f,0f,0.6f},Policy.tint(origin,0xff0000,-1))
            || !java.util.Arrays.equals(new float[]{0.25f,0.5f,1f,0f},Policy.tint(origin,-1,0))
            || !java.util.Arrays.equals(new float[]{0f,1f,0f,1f},Policy.tint(origin,0x00ff00,100))
            || !java.util.Arrays.equals(origin,new float[]{0.25f,0.5f,1f,0.6f})
            || Policy.range(301,300)!=-1 || Policy.range(300,300)!=300 || Policy.range(-2,100)!=-1)
            throw new AssertionError("材质颜色、透明度或参数范围错误");
        System.out.println("PASS: " + admissionCases + " admission + allowlist + 10 override/SDK + 8 restart + 160 corner + 8 style checks");
    }
}
