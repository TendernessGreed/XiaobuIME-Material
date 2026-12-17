package com.xiaobuIME.material;

import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

final class MaterialConditions {
    interface Query { Object read() throws ReflectiveOperationException; }

    private static Object safe(Query q) {
        try { return q.read(); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { return null; }
    }

    private static Object call(Class<?> type, Object target, String name, Class<?> result)
            throws ReflectiveOperationException {
        Method m=type.getDeclaredMethod(name);
        if (Modifier.isStatic(m.getModifiers())!=(target==null) ||
                (result!=null && m.getReturnType()!=result)) return null;
        m.setAccessible(true);
        return m.invoke(target);
    }

    private static Object field(Class<?> type,String name) throws ReflectiveOperationException {
        Field f=type.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    static String read(Method check,Boolean allowed,Boolean current) {
        String base="上次应用准入="+allowed+" 内部材质状态="+current;
        Class<?> type=check.getDeclaringClass();
        // 混淆接口仅按已识别的结构读取，失败时保留未知状态。
        if (!type.getName().equals("com.oplus.keyboard.base.util.f") || !check.getName().equals("b"))
            return base+" 未识别条件接口";
        ClassLoader loader=type.getClassLoader();
        Object sdk=safe(()->call(loader.loadClass("com.oplus.dmp.sdk.d"),null,"v",int.class));
        Object live=safe(()->{
            Object a=field(type,"a");
            return a.getClass().getMethod("getValue").invoke(a);
        });
        Object flag=safe(()->field(type,"c"));
        Object theme=safe(()->call(type,null,"c",boolean.class));
        Object support=safe(()->{
            Object t=call(loader.loadClass("c.a.c.i.obf.L"),null,"C",null);
            return call(t.getClass(),t,"r",boolean.class);
        });
        Object mode=safe(()->{
            Method m=loader.loadClass("com.oplus.keyboard.utils.storage.a")
                .getDeclaredMethod("f",String.class,String.class,String.class);
            if(m.getReturnType()!=String.class || !Modifier.isStatic(m.getModifiers())) return null;
            m.setAccessible(true);
            return m.invoke(null,null,"key_day_night_mode","MODE_FOLLOW_SYS");
        });
        Boolean sdkOk=sdk instanceof Integer ? (Integer)sdk>=40 : null;
        String reason="";
        if(Boolean.FALSE.equals(sdkOk)) reason+=" SDK不足";
        if(Boolean.FALSE.equals(live)) reason+=" f.a关闭";
        if(Boolean.FALSE.equals(flag)) reason+=" f.c关闭";
        if(Boolean.FALSE.equals(theme)) reason+=" 主题条件未通过";
        return base+" OplusSDK="+sdk+" 达到40="+sdkOk+" f.a="+(live instanceof Boolean?live:null)
            +" f.c="+(flag instanceof Boolean?flag:null)+" 主题支持="+support
            +" 日夜模式="+(mode==null?"未知":"MODE_FOLLOW_SYS".equals(mode)?"跟随系统":"其他配置")
            +" 主题综合判断="+theme+" 已检测到的阻断项="+(reason.isEmpty()?"无":reason)+"（null 为未知）";
    }
}
