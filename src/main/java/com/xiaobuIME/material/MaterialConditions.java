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

    static Method sdkMethod(ClassLoader loader) throws ReflectiveOperationException {
        try {
            Method m=loader.loadClass("com.oplus.keyboard.utils.os.b").getDeclaredMethod("a");
            if(Modifier.isStatic(m.getModifiers()) && m.getReturnType()==int.class) return m;
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {}
        return loader.loadClass("com.oplus.dmp.sdk.d").getDeclaredMethod("v");
    }

    static String read(Method check,Boolean allowed,Boolean current) {
        String base="上次应用准入="+allowed+" 内部材质状态="+current;
        Class<?> type=check.getDeclaringClass();
        // 混淆接口仅按已识别的结构读取，失败时保留未知状态。
        if (!type.getName().equals("com.oplus.keyboard.base.util.f") || !check.getName().equals("b"))
            return base+" 未识别条件接口";
        ClassLoader loader=type.getClassLoader();
        Object sdk=safe(()->sdkMethod(loader).invoke(null));
        Object live=safe(()->{
            Object a=field(type,"a");
            return a.getClass().getMethod("getValue").invoke(a);
        });
        Object flag=safe(()->field(type,"c"));
        Object theme=safe(()->call(type,null,"c",boolean.class));
        return base+" OplusSDK="+sdk+" 达到40="+(sdk instanceof Integer?(Integer)sdk>=40:null)
                +" f.a="+(live instanceof Boolean?live:null)+" f.c="+(flag instanceof Boolean?flag:null)+" f.c()="+theme;
    }

    static boolean known(Method m) {
        return m!=null && m.getName().equals("b") &&
            m.getDeclaringClass().getName().equals("com.oplus.keyboard.base.util.f");
    }

    static Boolean support(ClassLoader loader) {
        Object modern=safe(()->{
            Object t=call(loader.loadClass("h.i"),null,"v",null);
            return call(loader.loadClass("com.oplus.keyboard.base.theme.b"),t,"s",boolean.class);
        });
        if(modern instanceof Boolean) return (Boolean)modern;
        Object support=safe(()->{
            Object t=call(loader.loadClass("c.a.c.i.obf.L"),null,"C",null);
            return call(loader.loadClass("com.oplus.keyboard.base.theme.b"),t,"r",boolean.class);
        });
        return support instanceof Boolean?(Boolean)support:null;
    }

    static String mode(ClassLoader loader) {
        Object mode=safe(()->{
            Method m=loader.loadClass("com.oplus.keyboard.utils.storage.a")
                .getDeclaredMethod("f",String.class,String.class,String.class);
            if(m.getReturnType()!=String.class || !Modifier.isStatic(m.getModifiers())) return null;
            m.setAccessible(true);
            return m.invoke(null,null,"key_day_night_mode","MODE_FOLLOW_SYS");
        });
        if("MODE_FOLLOW_SYS".equals(mode)) return "跟随系统";
        if("MODE_NIGHT_YES".equals(mode)) return "始终开启";
        if("MODE_NIGHT_NO".equals(mode)) return "始终关闭";
        return "未知";
    }
}
