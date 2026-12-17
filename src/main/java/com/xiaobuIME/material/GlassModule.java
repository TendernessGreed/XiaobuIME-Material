package com.xiaobuIME.material;

import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.util.Log;
import android.view.inputmethod.EditorInfo;
import android.inputmethodservice.InputMethodService;
import android.view.ViewGroup;
import android.text.InputType;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import io.github.libxposed.api.XposedModule;

public final class GlassModule extends XposedModule {
    private volatile WeakReference<InputMethodService> ime = new WeakReference<>(null);
    private volatile WeakReference<Object> background = new WeakReference<>(null);
    private volatile Method writer;
    private volatile boolean smart=Policy.SMART_DEFAULT, enabled=true;
    private boolean exiting;
    private int radius=-1;
    private final ThreadLocal<Integer> drawing=new ThreadLocal<>();
    private static final String TAG = "XiaobuMaterial";
    private volatile int state = Policy.SCANNING;

    private volatile int latest = Policy.WAITING;
    private volatile Method material;
    private boolean started;
    private volatile Method styleWriter;
    private final ThreadLocal<Boolean> styling=new ThreadLocal<>();
    private boolean custom, globalStyle, styleTarget, applied;
    private int rgb=-1, alpha=-1, blur=-1, nativeAlpha=-1, nativeBlur=-1;
    private WeakReference<Object> styleOwner=new WeakReference<>(null);

    @Override public void onPackageReady(PackageReadyParam param) {
        if (!Policy.HOST.equals(param.getPackageName()) || !param.isFirstPackage()) return;
        try {
            ClassLoader loader = param.getClassLoader();
            // 监听宿主进程的输入法服务生命周期，允许厂商重命名服务子类。
            Method create = android.inputmethodservice.InputMethodService.class.getDeclaredMethod("onCreate");
            hook(create).setId("xiaobu_material_start").intercept(chain -> {
                Object result = chain.proceed();
                Context app = ((Context) chain.getThisObject()).getApplicationContext();
                if (app != null && Policy.HOST.equals(app.getPackageName())) {
                    ime=new WeakReference<>((InputMethodService)chain.getThisObject());
                    start(app, loader);
                }
                return result;
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            log(Log.WARN, TAG, "未接入输入法服务", e);
        }
    }

    private synchronized void start(Context app, ClassLoader loader) {
        if (started) return;
        started = true;
        SharedPreferences saved=app.getSharedPreferences(Policy.MODULE,0);
        globalStyle=saved.getBoolean(Policy.GLOBAL,false);
        custom=saved.getBoolean(Policy.CUSTOM,false);
        rgb=saved.getInt(Policy.RGB,-1);
        alpha=saved.getInt(Policy.ALPHA,-1);
        blur=saved.getInt(Policy.BLUR,-1);
        enabled=app.getSharedPreferences("com.xiaobuIME.material",0).getBoolean(Policy.ENABLED,true);
        smart=app.getSharedPreferences("com.xiaobuIME.material",0).getBoolean(Policy.SMART,Policy.SMART_DEFAULT);
        try {
            // 只接受本模块签名权限的设置与查询，回复不含包名或输入内容。
            IntentFilter filter = new IntentFilter(Policy.ACTION);
            filter.addAction(Policy.RESTART);

            app.registerReceiver(new Monitor(), filter,
                    Policy.PERMISSION, null, Context.RECEIVER_EXPORTED);
            app.sendBroadcast(new Intent(Policy.SYNC).setClassName(
                    "com.xiaobuIME.material","com.xiaobuIME.material.CornerSettings"),Policy.PERMISSION);
        } catch (RuntimeException e) {
            log(Log.WARN, TAG, "状态接收器不可用", e);
        }
        new Thread(() -> install(app,loader), "XiaobuMaterial-Scan").start();
    }

    private void install(Context app, ClassLoader loader) {
        try {
            PackageManager pm = app.getPackageManager();
            ApplicationInfo info = app.getApplicationInfo();
            java.util.List<String> files = new java.util.ArrayList<>();
            files.add(info.sourceDir);
            if (info.splitSourceDirs!=null) java.util.Collections.addAll(files,info.splitSourceDirs);
            MaterialFinder.Match found = MaterialFinder.find(files.toArray(new String[0]));
            if (found == null) {
                state = Policy.FAILED;
                log(Log.WARN, TAG, "未找到唯一的原生材质应用判断");
                return;
            }
            Method gate=loader.loadClass(found.gate.owner).getDeclaredMethod(found.gate.name, EditorInfo.class);
            if (gate.getReturnType()!=boolean.class) { state=Policy.FAILED; return; }
            gate.setAccessible(true);
            // 读状态的接口和主功能独立，缺少前者时仍可扩展材质。
            if (found.check!=null) {
                try {
                    Method check=loader.loadClass(found.check.owner).getDeclaredMethod(found.check.name);
                    if (isStatic(check, boolean.class)) {
                        check.setAccessible(true);
                        material=check;
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
            }
            for (MaterialFinder.Ref site : found.callers) {
                try {
                    Class<?>[] types=site.desc.equals("(ZZ)V") ? new Class<?>[]{boolean.class,boolean.class}
                            : site.desc.endsWith(";Z)V") ? new Class<?>[]{EditorInfo.class,boolean.class}
                            : new Class<?>[]{EditorInfo.class};
                    Method caller=loader.loadClass(site.owner).getDeclaredMethod(site.name,types);
                    if (caller.getReturnType()==void.class) deoptimize(caller);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
            }
            hook(gate).setId("xiaobu_material_app").intercept(chain -> {
                Object original = chain.proceed();
                if (!enabled) return original;
                EditorInfo editor = (EditorInfo) chain.getArg(0);
                String name = editor == null ? null : editor.packageName;
                boolean allowed = Boolean.TRUE.equals(original);
                Boolean system = null;
                if (!allowed && Policy.eligible(name)) {
                    try {
                        ApplicationInfo ai = pm.getApplicationInfo(name, PackageManager.ApplicationInfoFlags.of(0));
                        system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM
                                | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
                    } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {}
                }
                int decision = Policy.decide(enabled, allowed, name, system);
                latest = decision;
                if (decision == Policy.EXTENDED) return Boolean.TRUE;
                return original;
            });
            state = Policy.LOADED;
            try {
                installCorners(app,loader,found);
                if (found.style!=null) {
                    try { installStyle(app,loader,found.style); }
                    catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                        log(Log.WARN,TAG,"保留原生材质参数",e);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                log(Log.WARN,TAG,"保留原生圆角",e);
            }
        } catch (ReflectiveOperationException | java.io.IOException
                 | RuntimeException | LinkageError e) {
            state = Policy.FAILED;
            log(Log.WARN, TAG, "宿主接口不匹配，保留原有行为", e);
        }
    }

    private void scene(Context app, EditorInfo editor) {
        styleTarget=enabled && editor!=null && Policy.styleTarget(editor.packageName,globalStyle,false);
        radius=-1;
        if (!enabled || editor==null || !Policy.eligible(editor.packageName)) return;
        try {
            ApplicationInfo info=app.getPackageManager().getApplicationInfo(editor.packageName,
                    PackageManager.ApplicationInfoFlags.of(0));
            boolean third=(info.flags & (ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0;
            styleTarget=Policy.styleTarget(editor.packageName,globalStyle,third);
            boolean multi=(editor.inputType & InputType.TYPE_MASK_CLASS)==InputType.TYPE_CLASS_TEXT
                    && (editor.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE)!=0;
            // 仅读取编辑器公开的提示，不访问已输入的文字。评论框经常也带多行标志。
            if (multi && editor.hintText!=null) {
                String hint=editor.hintText.toString();
                if (hint.contains("评论") || hint.contains("回复") || hint.contains("留下你的想法")
                        || hint.contains("发送消息") || hint.contains("说点什么")) multi=false;
            }
            radius=Policy.editorCorners(editor.packageName,enabled,smart,third,editor.imeOptions & EditorInfo.IME_MASK_ACTION,multi);
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {}
    }

    private void refresh(Context app) {
        InputMethodService service=ime.get();
        Method m=writer;
        if (service==null || m==null) return;
        try {
            scene(app,service.getCurrentInputEditorInfo());
            Object owner=background.get();
            if (!service.isInputViewShown()) return;
            if (owner!=null) m.invoke(owner);
            Method apply=styleWriter;
            Object target=styleOwner.get();
            if (target==null) target=owner;
            if (apply!=null && target!=null && (applied || useStyle()) && material!=null
                    && Boolean.TRUE.equals(material.invoke(null))) apply.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
    }

    private boolean useStyle() {
        return enabled && styleTarget && custom && (rgb>=0 || alpha>=0 || blur>=0);
    }

    // 限定在已识别的主键盘材质写入调用栈，避免波及其他窗口或弹出菜单。
    private void installStyle(Context app,ClassLoader loader,MaterialFinder.Ref ref)
            throws ReflectiveOperationException {
        Method write=loader.loadClass(ref.owner).getDeclaredMethod(ref.name);
        write.setAccessible(true);
        Method mix=loader.loadClass("com.oplus.graphics.OplusBlurParam")
                .getDeclaredMethod("setMaterialParams",int.class,float[].class,float[].class);
        Method set=loader.loadClass("com.oplus.view.ViewRootManager").getDeclaredMethod("setBlurRadius",int.class);
        hook(mix).setId("xiaobu_material_tint").intercept(chain -> {
            if (!Boolean.TRUE.equals(styling.get())) return chain.proceed();
            float[] original=(float[])chain.getArg(2);
            if (original==null || original.length!=4 || (Integer)chain.getArg(0)!=1) return chain.proceed();
            nativeAlpha=Math.round(original[3]*100);
            if (!useStyle() || (rgb<0 && alpha<0)) return chain.proceed();
            return chain.proceed(new Object[]{chain.getArg(0),chain.getArg(1),Policy.tint(original,rgb,alpha)});
        });
        hook(set).setId("xiaobu_material_radius").intercept(chain -> {
            if (!Boolean.TRUE.equals(styling.get())) return chain.proceed();
            nativeBlur=(Integer)chain.getArg(0);
            if (nativeBlur<=0 || !useStyle() || blur<0) return chain.proceed();
            return chain.proceed(new Object[]{blur});
        });
        try { deoptimize(write); } catch (RuntimeException ignored) {}
        hook(write).setId("xiaobu_material_style").intercept(chain -> {
            if (Looper.myLooper()!=Looper.getMainLooper() || styling.get()!=null) return chain.proceed();
            InputMethodService service=ime.get();
            if (service==null) return chain.proceed();
            scene(app,service.getCurrentInputEditorInfo());
            styleOwner=new WeakReference<>(chain.getThisObject());
            styling.set(true);
            try {
                Object result=chain.proceed();
                applied=useStyle();
                return result;
            } finally { styling.remove(); }
        });
        styleWriter=write;
        new Handler(Looper.getMainLooper()).post(()->refresh(app));
    }

    private void installCorners(Context app,ClassLoader loader,MaterialFinder.Match match)
            throws ReflectiveOperationException {
        InputMethodService service=ime.get();
        if (match.corners==null || service==null) {
            log(Log.WARN,TAG,"未定位到唯一键盘背景，保留原生圆角");
            return;
        }
        Method m=loader.loadClass(match.corners.owner).getDeclaredMethod(match.corners.name);
        m.setAccessible(true);
        Method setter=loader.loadClass("com.oplus.view.ViewRootManager").getDeclaredMethod(
                "setCornerRadius",float.class,float.class,float.class,float.class);
        // 只在主键盘背景更新的调用栈中改动前两个半径。底部有圆角的悬浮键盘保持原样。
        hook(setter).setId("xiaobu_corner_surface").intercept(chain -> {
            Integer dp=drawing.get();
            if (dp==null || (Float)chain.getArg(2)!=0f || (Float)chain.getArg(3)!=0f)
                return chain.proceed();
            float px=dp*app.getResources().getDisplayMetrics().density;
            return chain.proceed(new Object[]{Math.min(px,(Float)chain.getArg(0)),
                    Math.min(px,(Float)chain.getArg(1)),chain.getArg(2),chain.getArg(3)});
        });
        if (match.edge!=null) {
            java.lang.reflect.Constructor<?> edge=loader.loadClass(match.edge.owner).getDeclaredConstructor(
                    ViewGroup.class,boolean.class,float.class,float.class,float.class,float.class);
            hook(edge).setId("xiaobu_corner_edge").intercept(chain -> {
                Integer dp=drawing.get();
                if (dp==null || (Boolean)chain.getArg(1) || (Float)chain.getArg(4)!=0f ||
                        (Float)chain.getArg(5)!=0f) return chain.proceed();
                Object[] args=chain.getArgs().toArray();
                float px=dp*app.getResources().getDisplayMetrics().density;
                args[2]=Math.min(px,(Float)args[2]);
                args[3]=Math.min(px,(Float)args[3]);
                return chain.proceed(args);
            });
        }
        for (String name:new String[]{"onStartInput","onStartInputView"}) {
            Method start=service.getClass().getMethod(name,EditorInfo.class,boolean.class);
            hook(start).setId("xiaobu_corner_"+name).intercept(chain -> {
                int old=radius;
                scene(app,(EditorInfo)chain.getArg(0));
                Object result=chain.proceed();
                if (old!=radius || name.equals("onStartInputView"))
                    new Handler(Looper.getMainLooper()).post(()->refresh(app));
                return result;
            });
        }
        try { deoptimize(m); } catch (RuntimeException ignored) {}
        hook(m).setId("xiaobu_corner_background").intercept(chain -> {
            if (Looper.myLooper()!=Looper.getMainLooper()) return chain.proceed();
            background=new WeakReference<>(chain.getThisObject());
            Integer prior=drawing.get();
            if (enabled && radius>=0) drawing.set(radius); else drawing.remove();
            try { return chain.proceed(); }
            finally { if (prior==null) drawing.remove(); else drawing.set(prior); }
        });
        writer=m;
        new Handler(Looper.getMainLooper()).post(()->refresh(app));
        log(Log.INFO,TAG,"键盘圆角已接入，轮廓同步="+(match.edge!=null));
    }

    private static boolean isStatic(Method m, Class<?> result) {
        return Modifier.isStatic(m.getModifiers()) && m.getReturnType() == result;
    }

    private final class Monitor extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (Policy.RESTART.equals(intent.getAction())) {
                // 仅允许当前已连接的键盘进程响应一次，避免旧请求影响新进程。
                long token=intent.getLongExtra("requested",0);
                if (exiting || !Policy.fresh(token,SystemClock.elapsedRealtime())
                        || intent.getLongExtra("start",-1)!=android.os.Process.getStartElapsedRealtime()) return;
                exiting=true;
                new Handler(Looper.getMainLooper()).postDelayed(() ->
                        android.os.Process.killProcess(android.os.Process.myPid()),150);
                return;
            }
            if (!Policy.ACTION.equals(intent.getAction())) return;
            try {
                ResultReceiver reply = intent.getParcelableExtra("reply", ResultReceiver.class);
                if (reply == null) return;
                Bundle data = new Bundle();
                boolean next=intent.getBooleanExtra(Policy.SMART,smart);
                boolean active=intent.getBooleanExtra(Policy.ENABLED,enabled);
                boolean global=intent.getBooleanExtra(Policy.GLOBAL,globalStyle);
                boolean use=intent.getBooleanExtra(Policy.CUSTOM,custom);
                int color=Policy.range(intent.getIntExtra(Policy.RGB,rgb),0xffffff);
                int opacity=Policy.range(intent.getIntExtra(Policy.ALPHA,alpha),100);
                int amount=Policy.range(intent.getIntExtra(Policy.BLUR,blur),300);
                if (next!=smart || active!=enabled || use!=custom || global!=globalStyle || color!=rgb || opacity!=alpha || amount!=blur) {
                    custom=use;
                    globalStyle=global;
                    rgb=color;
                    alpha=opacity;
                    blur=amount;
                    if (active!=enabled) {
                        latest=Policy.WAITING;
                    }
                    enabled=active;
                    smart=next;
                    context.getSharedPreferences("com.xiaobuIME.material",0).edit()
                            .putBoolean(Policy.GLOBAL,globalStyle).putBoolean(Policy.CUSTOM,custom).putInt(Policy.RGB,rgb)
                            .putInt(Policy.ALPHA,alpha).putInt(Policy.BLUR,blur)
                            .putBoolean(Policy.ENABLED,enabled).putBoolean(Policy.SMART,smart).apply();
                    refresh(context);
                }
                data.putBoolean(Policy.ENABLED,enabled);
                data.putBoolean("styleReady",styleWriter!=null);
                data.putInt("nativeAlpha",nativeAlpha);
                data.putInt("nativeBlur",nativeBlur);
                data.putBoolean("cornersReady",writer!=null);
                data.putBoolean(Policy.SMART,smart);
                data.putLong("start", android.os.Process.getStartElapsedRealtime());
                data.putInt("latest", latest);
                // 只在用户查看时读取宿主当前材质判断，不改写主题或系统开关。
                if (material!=null && state == Policy.LOADED && latest != Policy.WAITING) {
                    try { data.putBoolean("material", Boolean.TRUE.equals(material.invoke(null))); }
                    catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
                }
                reply.send(state, data);
            } catch (RuntimeException ignored) {}
        }
    }
}
