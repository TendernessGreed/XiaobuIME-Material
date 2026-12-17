package com.xiaobuIME.material;

public final class PolicyTest {
    public static void main(String[] args) {
        if(Policy.admission(true,true,false,"com.android.settings",true)!=Policy.EXTENDED ||
           Policy.admission(true,true,false,"com.demo",false)!=Policy.EXTENDED ||
           Policy.admission(false,true,false,"com.demo",false)!=Policy.ORIGINAL ||
           Policy.admission(true,false,false,"com.android.settings",true)!=Policy.SYSTEM)
            throw new AssertionError("强制放行策略错误");
        if (!Policy.CUSTOM_DEFAULT || !Policy.GLOBAL_DEFAULT) throw new AssertionError("自定义样式和全局生效应默认开启");
        if (!Policy.SMART_DEFAULT) throw new AssertionError("智能圆角应默认开启");
        for (boolean global : new boolean[]{false,true}) {
            if (!Policy.styleTarget("com.example.chat",global,true)
                    || Policy.styleTarget("com.oplus.notes",global,false)!=global
                    || Policy.styleTarget("com.android.mms",global,false)!=global
                    || Policy.styleTarget(Policy.HOST,global,false)
                    || Policy.styleTarget(null,global,false)
                    || Policy.styleTarget(" ",global,true))
                throw new AssertionError("样式作用范围错误");
        }
        int cases = 0;
        for (String name : new String[]{null,""," ","com.oplus.keyboard","android","com.android.mms","com.example.chat"}) {
            for (Boolean system : new Boolean[]{null,true,false}) {
                for (boolean original : new boolean[]{false,true}) {
                    int got = Policy.decide(true,original,name,system);
                    if (Policy.decide(false,original,name,system)!=Policy.ORIGINAL)
                        throw new AssertionError("总开关关闭时改变材质");
                    boolean change = !original && "com.example.chat".equals(name) && Boolean.FALSE.equals(system);
                    if (change != (got == Policy.EXTENDED)) throw new AssertionError(name);
                    if (original && got != Policy.ORIGINAL) throw new AssertionError("覆盖原生判断");
                    cases++;
                }
            }
        }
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
        System.out.println("PASS: " + (cases*2) + " policy + 8 restart + 160 corner + 8 style checks");
    }
}
