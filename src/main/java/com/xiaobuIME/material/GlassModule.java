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
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
    private volatile Collection<String> nativeAllowlist;
    private volatile Set<String> nativeAllowlistBaseline=Collections.emptySet();
    private final Set<String> addedToAllowlist=new HashSet<>();
    private volatile String allowlistStatus="未检查";

    private final Diagnostics diag=new Diagnostics();
    private volatile boolean paramsHook, edgeHook;
    private volatile int latest = Policy.WAITING;
    private volatile Method material;
    private volatile Boolean gateAllowed;
    private String lastConditions;
    private boolean started;
    private volatile Method styleWriter;
    private final ThreadLocal<Boolean> styling=new ThreadLocal<>();
    private boolean custom, styleTarget, applied;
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
            diag.failure("LSP 未接入输入法服务",e); log(Log.WARN, TAG, "未接入输入法服务", e);
        }
    }

    private synchronized void start(Context app, ClassLoader loader) {
        if (started) return;
        started = true;
        try { diag.framework=getFrameworkName()+" "+getFrameworkVersion()+" ("+getFrameworkVersionCode()+") API "+getApiVersion(); }
        catch (RuntimeException | LinkageError e) { diag.failure("框架信息",e); }
        SharedPreferences saved=app.getSharedPreferences(Policy.MODULE,0);
        rules=new StyleRules(saved.getString("profiles",""));
        custom=saved.getBoolean(Policy.CUSTOM,Policy.CUSTOM_DEFAULT);
        baseRgb=rgb=saved.getInt(Policy.RGB,-1);
        baseAlpha=alpha=saved.getInt(Policy.ALPHA,-1);
        baseBlur=blur=saved.getInt(Policy.BLUR,-1);
        enabled=app.getSharedPreferences("com.xiaobuIME.material",0).getBoolean(Policy.ENABLED,Policy.ENABLED_DEFAULT);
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
            diag.failure("LSP 状态接收器不可用",e); log(Log.WARN, TAG, "状态接收器不可用", e);
        }
        new Thread(() -> install(app,loader), "XiaobuMaterial-Scan").start();
    }

    private void install(Context app, ClassLoader loader) {
        try {
            ApplicationInfo info = app.getApplicationInfo();
            java.util.List<String> files = new java.util.ArrayList<>();
            files.add(info.sourceDir);
            if (info.splitSourceDirs!=null) java.util.Collections.addAll(files,info.splitSourceDirs);
            StringBuilder report=new StringBuilder();
            MaterialFinder.Match found = MaterialFinder.findWithReport(report,files.toArray(new String[0]));
            if(found!=null) report.append("\n准入=").append(found.gate).append("\n状态=").append(found.check)
                    .append("\n键盘背景=").append(found.corners).append("\n轮廓=").append(found.edge)
                    .append("\n材质写入=").append(found.style).append("\n原生名单候选=").append(found.allowlists);
            diag.hooks=report.toString();
            diag.event("INFO",diag.hooks);
            if (found == null) {
                state = Policy.FAILED;
                diag.error="LSP 未找到唯一的原生材质应用判断"; diag.event("WARN",diag.error); log(Log.WARN, TAG, "未找到唯一的原生材质应用判断");
                return;
            }
            Method gate=loader.loadClass(found.gate.owner).getDeclaredMethod(found.gate.name, EditorInfo.class);
            if (gate.getReturnType()!=boolean.class) throw new NoSuchMethodException();
            gate.setAccessible(true);
            findNativeAllowlist(loader,found.allowlists);
            // 会话建立前的诊断事件会被丢弃，因此把名单结果并入启动摘要，便于报告和状态查询读取。
            if(diag.hooks!=null) diag.hooks=diag.hooks+"\n原生名单="+allowlistStatus;
            // 读状态的接口和主功能独立，缺少前者时仍可扩展材质。
            if (found.check!=null) {
                try {
                    Method check=loader.loadClass(found.check.owner).getDeclaredMethod(found.check.name);
                    if (isStatic(check, boolean.class)) {
                        check.setAccessible(true);
                        material=check;
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { diag.failure("获取材质状态方法",ignored); }
            }
            for (MaterialFinder.Ref site : found.callers) {
                try {
                    Class<?>[] types=site.desc.equals("(ZZ)V") ? new Class<?>[]{boolean.class,boolean.class}
                            : site.desc.endsWith(";Z)V") ? new Class<?>[]{EditorInfo.class,boolean.class}
                            : new Class<?>[]{EditorInfo.class};
                    Method caller=loader.loadClass(site.owner).getDeclaredMethod(site.name,types);
                    if (caller.getReturnType()==void.class) deoptimize(caller);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { diag.failure("调用点反优化",ignored); }
            }
            hook(gate).setId("xiaobu_material_app").intercept(chain -> {
                EditorInfo editor = (EditorInfo) chain.getArg(0);
                String name = editor == null ? null : editor.packageName;
                currentPackage=name;
                boolean allow=enabled;
                if (allow) addNativeAllowlist(name);
                Object original = chain.proceed();
                if (!enabled && !diag.active()) return original;
                Boolean allowed = original instanceof Boolean ? (Boolean) original : null;
                int decision = Policy.admission(allow,allowed,name);
                originalGate=Boolean.TRUE.equals(allowed);
                gateAllowed=originalGate || decision==Policy.EXTENDED;
                latest = decision;
                if(diag.active()) diag.event("INFO","准入 总开关="+enabled+" 原生允许="+allowed
                        +" 模块放行="+(decision==Policy.EXTENDED)
                        +" 最终允许="+(originalGate || decision==Policy.EXTENDED)+" 决策码="+decision);
                if (decision == Policy.EXTENDED) return Boolean.TRUE;
                return original;
            });
            installKeys(app,loader);
            installMaterialOverrides(material);
            state = Policy.LOADED;
            diag.event("INFO","材质判断 Hook 成功");
            try {
                installCorners(app,loader,found);
                if (found.style!=null) {
                    try { installStyle(app,loader,found.style); }
                    catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                        diag.failure("LSP 保留原生材质参数",e); log(Log.WARN,TAG,"保留原生材质参数",e);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                diag.failure("LSP 保留原生圆角",e); log(Log.WARN,TAG,"保留原生圆角",e);
            }
        } catch (ReflectiveOperationException | java.io.IOException
                 | RuntimeException | LinkageError e) {
            state = Policy.FAILED;
            diag.failure("LSP 宿主接口不匹配，保留原有行为",e); log(Log.WARN, TAG, "宿主接口不匹配，保留原有行为", e);
        }
    }

    private volatile StyleRules rules=new StyleRules("");
    private volatile String currentPackage;
    private volatile int[] resolved;
    private volatile boolean keyBackgroundHit, keyColorHit, keyPressHit;
    private volatile boolean keyOverrides;
    private int baseRgb=-1,baseAlpha=-1,baseBlur=-1;

    // 仅在按键绘制调用栈内使用。状态随绘制结束释放，不保存任何输入内容。
    private static final class Frame {
        final int[] style;
        final boolean digit;
        android.graphics.drawable.Drawable background;
        boolean pressed;
        Frame(int[] style, boolean digit) {this.style=style;this.digit=digit;}
    }
    private final ThreadLocal<Frame> frame=new ThreadLocal<>();
    private void installKeys(Context app,ClassLoader loader) {
        try {
            Class<?> view=loader.loadClass("com.oplus.keyboard.input.view.body.t");
            Class<?> key=loader.loadClass("com.oplus.keyboard.base.entity.f");
            Class<?> canvas=android.graphics.Canvas.class;
            Class<?> drawable=android.graphics.drawable.Drawable.class;
            Method draw=view.getDeclaredMethod("g",canvas,key);
            Method lookup=view.getDeclaredMethod("j",key,boolean.class);
            Method paint=view.getDeclaredMethod("e",canvas,drawable);
            Field mark=key.getDeclaredField("t");
            if(mark.getType()!=String.class || draw.getReturnType()!=void.class ||
                lookup.getReturnType()!=drawable || !Modifier.isStatic(lookup.getModifiers()) ||
                paint.getReturnType()!=void.class) return;
            mark.setAccessible(true);
            hook(draw).setId("xb_key_frame").intercept(chain->{
                int[] s=resolved;
                if(!keyOverrides || s==null || !styleTarget || !enabled || frame.get()!=null) return chain.proceed();
                String label=null;
                try {label=(String)mark.get(chain.getArg(1));} catch(Exception ignored) {}
                frame.set(new Frame(s,label!=null && !label.isEmpty() && Character.isDigit(label.charAt(0))));
                try {return chain.proceed();} finally {frame.remove();}
            });
            // j 统一选择 bgKeyNormalBlur、bgKeyNormal、bgFuncKeyNormal、
            // bgEnterOtherNormal 及相应的 Pressed 背景；e 是宿主设置 alpha 之后的实际绘制入口。
            hook(lookup).setId("xb_key_lookup").intercept(chain->{
                Object result=chain.proceed();
                Frame f=frame.get();
                if(f!=null) {
                    f.background=(android.graphics.drawable.Drawable)result;
                    f.pressed=Boolean.TRUE.equals(chain.getArg(1));
                }
                return result;
            });
            hook(paint).setId("xb_key_paint").intercept(chain->{
                Frame f=frame.get();
                if(f==null || f.background==null || chain.getArg(1)!=f.background) return chain.proceed();
                android.graphics.Canvas c=(android.graphics.Canvas)chain.getArg(0);
                android.graphics.drawable.Drawable d=f.background;
                android.graphics.Rect b=d.getBounds();
                if(b.isEmpty()) return chain.proceed();
                int[] s=f.style;
                int opacity=f.pressed?-1:s[3],old=d.getAlpha(),save=c.save();
                try {
                    float density=app.getResources().getDisplayMetrics().density;
                    keyBackgroundHit=true;
                    if(f.pressed) keyPressHit=true;
                    float scale=s[15]/1000f;
                    float sx=Math.max(.2f,scale-s[16]*density/b.width());
                    float sy=Math.max(.2f,scale-s[17]*density/b.height());
                    c.scale(sx,sy,b.exactCenterX(),b.exactCenterY());
                    if(s[5]>=0) {
                        android.graphics.Path path=new android.graphics.Path();
                        float r=s[5]*density;
                        path.addRoundRect(b.left,b.top,b.right,b.bottom,r,r,android.graphics.Path.Direction.CW);
                        c.clipPath(path);
                    }
                    if(opacity>=0) d.setAlpha(opacity);
                    return chain.proceed();
                } finally {
                    c.restoreToCount(save);
                    if(opacity>=0) d.setAlpha(old);
                }
            });
            deoptimize(draw);
            diag.hooks+="\n按键背景与布局已接入";
            Class<?> type=loader.loadClass("com.oplus.keyboard.base.enums.KeyboardType");
            Method color=loader.loadClass("c.a.c.i.obf.L").getDeclaredMethod("I",type,String.class);
            if(!isStatic(color,Integer.class)) return;
            hook(color).setId("xb_key_color").intercept(chain->{
                Frame f=frame.get();
                Object orig=chain.proceed();
                if(f==null || !(orig instanceof Integer)) return orig;
                int slot=switch(String.valueOf(chain.getArg(1))) {
                    case "colorKeyMain" -> 9;
                    case "colorKeyMark" -> f.digit?10:11;
                    case "colorFuncIcon","colorFuncKey","colorEnterOtherText","colorKeyIconTint" -> 12;
                    default -> -1;
                };
                if(slot>=0 && f.style[slot]>=0) keyColorHit=true;
                return slot<0 || f.style[slot]<0 ? orig : Integer.valueOf(0xff000000|f.style[slot]);
            });
            deoptimize(view.getDeclaredMethod("n",key));
            diag.hooks+="\n按键文字配色已接入";
        } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {
            diag.failure("按键外观接口不匹配，保留未接入部分的原始效果",e);
        }
    }

    private void scene(Context app, EditorInfo editor) {
        currentPackage=editor==null?null:editor.packageName;
        styleTarget=enabled && Policy.styleTarget(currentPackage);
        resolved=null;
        rgb=baseRgb; alpha=baseAlpha; blur=baseBlur;
        radius=-1;
        if (!styleTarget) return;
        try {
            ApplicationInfo info=null;
            try { info=app.getPackageManager().getApplicationInfo(editor.packageName,PackageManager.ApplicationInfoFlags.of(0)); }
            catch(PackageManager.NameNotFoundException ignored) {}
            boolean third=info!=null && (info.flags & (ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0;
            boolean multi=(editor.inputType & InputType.TYPE_MASK_CLASS)==InputType.TYPE_CLASS_TEXT
                    && (editor.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE)!=0;
            // 仅读取编辑器公开的提示，不访问已输入的文字。评论框经常也带多行标志。
            boolean multiline=multi;
            boolean chat=false;
            if (editor.hintText!=null) {
                String hint=editor.hintText.toString();
                if (hint.contains("评论") || hint.contains("回复") || hint.contains("留下你的想法")
                        || hint.contains("发送消息") || hint.contains("说点什么")) {multi=false;chat=true;}
            }
            int action=editor.imeOptions & EditorInfo.IME_MASK_ACTION;
            int[] params=rules.resolve(currentPackage,android.content.res.Resources.getSystem().getConfiguration().isNightModeActive(),
                    custom,third,smart,action,multi,chat,baseRgb,baseAlpha,baseBlur);
            boolean used=false;
            for(int i=3;i<13;i++) if(params[i]>=0) {used=true;break;}
            keyOverrides=used;
            resolved=params;
            rgb=params[0];alpha=params[1];blur=params[2];
            radius=info==null?-1:params[13];
            if(diag.active()) {
                String kind=Policy.MODULE.equals(editor.packageName)?"模块测试":action==3?"搜索":
                        action==4?"发送/聊天":multi?"多行编辑":multiline?"评论/回复":"普通或未知";
                diag.event("DEBUG","场景="+kind+" 多行标志="+multiline+" 应用="+(third?"第三方":"系统")+" 智能圆角="+smart
                        +" 目标="+(radius<0?"原生":radius+"dp")+" 样式="+styleReason());
            }
        } catch (RuntimeException ignored) { diag.failure("场景识别",ignored); }
    }

    private void refresh(Context app) {
        InputMethodService service=ime.get();
        Method m=writer;
        if (service==null || state!=Policy.LOADED) return;
        try {
            scene(app,service.getCurrentInputEditorInfo());
            Object owner=background.get();
            if (!service.isInputViewShown()) return;
            if (owner!=null && m!=null) m.invoke(owner);
            if(service.getWindow()!=null && service.getWindow().getWindow()!=null) invalidateKeyboard(service.getWindow().getWindow().getDecorView());
            if(diag.active()) diag.event("DEBUG","刷新 键盘背景="+(owner!=null)+" "+styleReason());
            Method apply=styleWriter;
            Object target=styleOwner.get();
            if (target==null) target=owner;
            if (apply!=null && target!=null && (applied || useStyle()) && material!=null
                    && Boolean.TRUE.equals(material.invoke(null))) apply.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { diag.failure("材质刷新",ignored); }
    }

    private static void invalidateKeyboard(android.view.View view) {
        if(view instanceof ViewGroup group) {
            for(int i=0;i<group.getChildCount();i++) invalidateKeyboard(group.getChildAt(i));
        }
        view.invalidate();
    }

    private String styleReason() {
        if(!enabled) return "总开关关闭";
        if(!custom && !useStyle()) return "自定义关闭";
        if(!styleTarget) return "不在生效范围";
        return useStyle()?"使用自定义参数":"参数均跟随原生";
    }

    private boolean useStyle() {
        return enabled && styleTarget && (rgb>=0 || alpha>=0 || blur>=0);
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
            if (original==null || original.length!=4 || (Integer)chain.getArg(0)!=1) {
                diag.event("WARN","混色参数布局不匹配，跳过写入");
                return chain.proceed();
            }
            nativeAlpha=Math.round(original[3]*100);
            boolean change=useStyle() && (rgb>=0 || alpha>=0);
            float[] out=change?Policy.tint(original,rgb,alpha):original;
            Object result=change?chain.proceed(new Object[]{chain.getArg(0),chain.getArg(1),out}):chain.proceed();
            if(diag.active()) diag.event("INFO","setMaterialParams 原生 RGBA="+java.util.Arrays.toString(original)
                    +" 写入 RGBA="+java.util.Arrays.toString(out)+" 不透明度="+Math.round(out[3]*100)+"%");
            return result;
        });
        hook(set).setId("xiaobu_material_radius").intercept(chain -> {
            if (!Boolean.TRUE.equals(styling.get())) return chain.proceed();
            nativeBlur=(Integer)chain.getArg(0);
            boolean change=nativeBlur>0 && useStyle() && blur>=0;
            Object result=change?chain.proceed(new Object[]{blur}):chain.proceed();
            if(diag.active()) diag.event("INFO","setBlurRadius 原生="+nativeBlur+"px 写入="+(change?blur:nativeBlur)+"px");
            return result;
        });
        try {
            Method params=set.getDeclaringClass().getDeclaredMethod("setBlurParams",mix.getDeclaringClass());
            hook(params).setId("xiaobu_material_diagnostic").intercept(chain -> {
                Object result=chain.proceed();
                if(diag.active() && Boolean.TRUE.equals(styling.get())) diag.event("DEBUG","setBlurParams 已调用并返回");
                return result;
            });
            paramsHook=true;
        } catch(ReflectiveOperationException | RuntimeException | LinkageError e) { diag.failure("setBlurParams",e); }
        try { deoptimize(write); } catch (RuntimeException ignored) { diag.failure("样式反优化",ignored); }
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
                if(diag.active()) {
                    diag.event("INFO","主键盘材质写入流程返回 "+styleReason());
                    if(material!=null) {
                        try { diag.event("INFO","写入后内部材质状态="+material.invoke(null)); }
                        catch(ReflectiveOperationException | RuntimeException | LinkageError e) { diag.failure("读取内部材质状态",e); }
                    }
                }
                return result;
            } finally { styling.remove(); }
        });
        styleWriter=write;
        new Handler(Looper.getMainLooper()).post(()->refresh(app));
    }

    // 优先使用 DEX 定位到的宿主静态集合；值、包名标记或可写性任一不符时只记录并保留准入覆盖。
    private void findNativeAllowlist(ClassLoader loader,List<MaterialFinder.FieldRef> candidates) {
        allowlistStatus="未找到可修改的原生名单";
        int candidatesRead=0,collections=0;
        for(MaterialFinder.FieldRef ref:candidates) {
            try {
                Field field=loader.loadClass(ref.owner).getDeclaredField(ref.name);
                candidatesRead++;
                if(!Modifier.isStatic(field.getModifiers())) continue;
                Class<?> declared=field.getType();
                if(declared!=Object.class && !Collection.class.isAssignableFrom(declared) && !Iterable.class.isAssignableFrom(declared)) continue;
                field.setAccessible(true);
                Object value=field.get(null);
                if(!(value instanceof Collection)) continue;
                collections++;
                Collection<?> checked=(Collection<?>)value;
                boolean matches;
                synchronized(checked) { matches=Policy.isNativeAllowlist(checked); }
                if(!matches) continue;
                @SuppressWarnings("unchecked")
                Collection<String> list=(Collection<String>)value;
                Set<String> baseline;
                synchronized(list) {
                    baseline=new HashSet<>(list);
                    addedToAllowlist.clear();
                    nativeAllowlistBaseline=baseline;
                    nativeAllowlist=list;
                }
                allowlistStatus="已接入 "+ref;
                diag.event("INFO","宿主原生模糊应用名单已接入 "+ref);
                return;
            } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {
                allowlistStatus="读取候选失败 "+ref+" "+e.getClass().getSimpleName();
                diag.failure("宿主原生模糊应用名单",e);
            }
        }
        allowlistStatus=candidatesRead==0?"宿主未提供名单候选字段"
                :collections==0?"宿主候选字段不是集合，保留准入覆盖"
                :"宿主原生准入为固定判断，无名单集合可修改，保留准入覆盖";
        diag.event("INFO","LSP 未定位到宿主原生模糊应用名单："+allowlistStatus);
    }

    private void addNativeAllowlist(String name) {
        Collection<String> list=nativeAllowlist;
        if(!enabled || list==null || !Policy.packageName(name)) return;
        boolean added=false;
        try {
            synchronized(list) {
                if(!enabled || list!=nativeAllowlist || list.contains(name) || nativeAllowlistBaseline.contains(name)) return;
                added=list.add(name);
                if(added) addedToAllowlist.add(name);
            }
        } catch(RuntimeException | LinkageError e) {
            nativeAllowlist=null;
            allowlistStatus="写入失败，后续不再修改";
            diag.failure("写入宿主原生模糊应用名单",e);
            return;
        }
        if(added) diag.event("INFO","已加入宿主原生模糊应用名单");
    }

    private void removeAddedAllowlist() {
        Collection<String> list=nativeAllowlist;
        if(list==null || addedToAllowlist.isEmpty()) return;
        try {
            synchronized(list) {
                for(String name:new ArrayList<>(addedToAllowlist))
                    if(!nativeAllowlistBaseline.contains(name)) list.remove(name);
                addedToAllowlist.clear();
            }
        } catch(RuntimeException | LinkageError e) {
            nativeAllowlist=null;
            allowlistStatus="移除失败，后续不再修改";
            diag.failure("移除宿主原生模糊应用名单",e);
        }
    }

    private void installCorners(Context app,ClassLoader loader,MaterialFinder.Match match)
            throws ReflectiveOperationException {
        InputMethodService service=ime.get();
        if(service!=null) {
            for (String name:new String[]{"onStartInput","onStartInputView"}) {
                Method start=service.getClass().getMethod(name,EditorInfo.class,boolean.class);
                hook(start).setId("xiaobu_lifecycle_"+name).intercept(chain -> {
                    EditorInfo editor=(EditorInfo)chain.getArg(0);
                    addNativeAllowlist(editor==null?null:editor.packageName);

                    if(diag.active()) diag.event("INFO","输入服务 "+name);
                    int old=radius;
                    scene(app,editor);
                    Object result=chain.proceed();
                    if (old!=radius || name.equals("onStartInputView"))
                        new Handler(Looper.getMainLooper()).post(()->{
                            refresh(app);
                            if(name.equals("onStartInputView") && material!=null) {
                                inputSeen=true;
                                if(diag.active()) try {
                                    Bundle snapshot=new Bundle();
                                    readTheme(snapshot);
                                    inspect(snapshot);
                                } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {
                                    diag.failure("输入时材质诊断",e);
                                }
                            }
                        });
                    return result;
                });
            }
        }
        if (match.corners==null || service==null) {
            diag.error=match.corners==null?"LSP 未定位到唯一键盘背景，保留原生圆角":"LSP 未取得输入法服务，保留原生圆角";
            diag.event("WARN",diag.error); log(Log.WARN,TAG,diag.error);
            return;
        }
        Method m=loader.loadClass(match.corners.owner).getDeclaredMethod(match.corners.name);
        m.setAccessible(true);
        Method setter=loader.loadClass("com.oplus.view.ViewRootManager").getDeclaredMethod(
                "setCornerRadius",float.class,float.class,float.class,float.class);
        // 只在主键盘背景更新的调用栈中改动前两个半径。底部有圆角的悬浮键盘保持原样。
        hook(setter).setId("xiaobu_corner_surface").intercept(chain -> {
            Integer dp=drawing.get();
            boolean floating=(Float)chain.getArg(2)!=0f || (Float)chain.getArg(3)!=0f;
            if(dp==null || floating) {
                if(diag.active()) diag.event("DEBUG","保持原生圆角 上沿px="+chain.getArg(0)+"/"+chain.getArg(1)+" 悬浮特征="+floating);
                return chain.proceed();
            }
            float px=dp*app.getResources().getDisplayMetrics().density;
            float left=px,right=px;
            Object result=chain.proceed(new Object[]{left,right,chain.getArg(2),chain.getArg(3)});
            if(diag.active()) diag.event("DEBUG","圆角 原生px="+chain.getArg(0)+"/"+chain.getArg(1)
                    +" 写入px="+left+"/"+right+" 悬浮特征=false");
            return result;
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
                args[2]=px;
                args[3]=px;
                Object result=chain.proceed(args);
                diag.event("DEBUG","轮廓圆角已同步");
                return result;
            });
            edgeHook=true;
        }
        try { deoptimize(m); } catch (RuntimeException ignored) { diag.failure("圆角反优化",ignored); }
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
        diag.event("INFO","LSP 键盘圆角已接入，轮廓同步="+edgeHook); log(Log.INFO,TAG,"键盘圆角已接入，轮廓同步="+(match.edge!=null));
    }

    private static boolean isStatic(Method m, Class<?> result) {
        return Modifier.isStatic(m.getModifiers()) && m.getReturnType() == result;
    }

    private volatile boolean inputSeen;
    private void readTheme(Bundle data) {
        if(!MaterialConditions.known(material)) return;
        ClassLoader loader=material.getDeclaringClass().getClassLoader();
        if(diag.active()) data.putString("night",MaterialConditions.mode(loader));
        Boolean support=MaterialConditions.support(loader);
        if(support!=null) data.putBoolean("support",support);
    }
    private volatile Boolean originalGate;
    private final ThreadLocal<Boolean> probing=new ThreadLocal<>();
    private final ThreadLocal<Boolean> raw=new ThreadLocal<>();

    private boolean overriding() {
        return Policy.materialOverride(enabled,raw.get()!=null);
    }

    // 仅限已识别的材质调用链，避免改写输入法其他功能的系统版本判断。
    private boolean materialCaller() {
        for(StackTraceElement frame:Thread.currentThread().getStackTrace()) {
            String owner=frame.getClassName();
            if(owner.equals("com.oplus.keyboard.base.util.f") ||
               ((owner.equals("com.oplus.keyboard.input.manager.v") || owner.equals("com.oplus.keyboard.input.manager.A")) && frame.getMethodName().equals("a"))) return true;
        }
        return false;
    }

    private void installMaterialOverrides(Method check) {
        if(!MaterialConditions.known(check)) return;
        Class<?> type=check.getDeclaringClass();
        ClassLoader loader=type.getClassLoader();
        try {
            Method sdk=MaterialConditions.sdkMethod(loader);
            if(isStatic(sdk,int.class)) hook(sdk).setId("material_sdk").intercept(chain->{
                Object value;
                try { value=chain.proceed(); }
                catch(RuntimeException | LinkageError e) {
                    if(!overriding() || !(materialCaller() || probing.get()!=null)) throw e;
                    diag.failure("系统版本不可用，按40尝试",e);
                    return 40;
                }
                if(overriding() && (materialCaller() || probing.get()!=null))
                    return Policy.materialSdk((Integer)value);
                return value;
            });
        } catch(Exception | LinkageError e) { diag.failure("厂商版本适配",e); }
        try {
            java.lang.reflect.Field field=type.getDeclaredField("a");
            field.setAccessible(true);
            Object live=field.get(null);
            if(live==null) throw new IllegalStateException("材质开关尚未初始化");
            Method get=field.getType().getMethod("getValue");
            hook(get).setId("material_live").intercept(chain->{
                if(overriding() && chain.getThisObject()==live) return Boolean.TRUE;
                return chain.proceed();
            });
        } catch(Exception | LinkageError e) { diag.failure("材质开关适配",e); }
        try {
            Method theme=type.getDeclaredMethod("c");
            if(isStatic(theme,boolean.class)) hook(theme).setId("material_theme").intercept(chain->{
                // 总开关同时解除夜间模式及主题/皮肤限制，诊断读取仍走宿主原始判断。
                if(overriding()) return Boolean.TRUE;
                return chain.proceed();
            });
            deoptimize(check);
        } catch(Exception | LinkageError e) { diag.failure("主题适配",e); }
    }

    private void inspect(Bundle data) throws ReflectiveOperationException {
        Boolean current=(Boolean)material.invoke(null);
        data.putBoolean("material",current);
        if(!diag.active()) { lastConditions=null; return; }
        String before;
        // 查询原生值时暂时跳过本线程的覆盖。f.c 字段是上次放行后实际写入的值。
        raw.set(true);
        try { before=MaterialConditions.read(material,originalGate,(Boolean)material.invoke(null)); }
        finally { raw.remove(); }
        probing.set(true);
        String effective;
        try { effective=MaterialConditions.read(material,gateAllowed,current); } finally { probing.remove(); }
        String detail="全局覆盖="+overriding()+" 夜间模式="+data.getString("night","未知")
                +" 主题支持="+data.get("support")+" 原生读取（f.c 为当前字段） "+before
                +" 生效读取 "+effective;
        data.putString("conditions",detail);
        if(!detail.equals(lastConditions)) diag.event("INFO",detail);
        lastConditions=detail;
    }

    private final class Monitor extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (Policy.RESTART.equals(intent.getAction())) {
                // 仅允许当前已连接的键盘进程响应一次，避免旧请求影响新进程。
                long token=intent.getLongExtra("requested",0);
                if (exiting || !Policy.fresh(token,SystemClock.elapsedRealtime())
                        || intent.getLongExtra("start",-1)!=android.os.Process.getStartElapsedRealtime()) return;
                exiting=true;
                diag.event("INFO","收到重启请求，准备退出");
                diag.flush();
                new Handler(Looper.getMainLooper()).postDelayed(() ->
                        android.os.Process.killProcess(android.os.Process.myPid()),150);
                return;
            }
            if (!Policy.ACTION.equals(intent.getAction())) return;
            try {
                ResultReceiver reply = intent.getParcelableExtra("reply", ResultReceiver.class);
                String config=intent.getStringExtra("profiles");
                if(config==null) config=rules.source;
                Bundle data = new Bundle();
                diag.configure(context,intent,data);
                if(diag.active()) data.putString("diagHooks",diag.hooks+"\n本进程按键绘制命中="+keyBackgroundHit
                        +" 按下="+keyPressHit+" 配色="+keyColorHit);
                data.putBoolean("diagEdge",edgeHook);
                data.putBoolean("diagParams",paramsHook);
                data.putBoolean("diagCheck",material!=null);
                data.putBoolean("diagConfigured",true);
                boolean next=intent.getBooleanExtra(Policy.SMART,smart);
                boolean active=intent.getBooleanExtra(Policy.ENABLED,enabled);
                boolean use=intent.getBooleanExtra(Policy.CUSTOM,custom);
                int color=Policy.range(intent.getIntExtra(Policy.RGB,rgb),0xffffff);
                int opacity=Policy.range(intent.getIntExtra(Policy.ALPHA,alpha),100);
                int amount=Policy.range(intent.getIntExtra(Policy.BLUR,blur),300);
                if (next!=smart || active!=enabled || use!=custom || color!=baseRgb || opacity!=baseAlpha || amount!=baseBlur || !config.equals(rules.source)) {
                    if(!config.equals(rules.source)) rules=new StyleRules(config);
                    custom=use;
                    baseRgb=rgb=color;
                    baseAlpha=alpha=opacity;
                    baseBlur=blur=amount;
                    if (active!=enabled) {
                        latest=Policy.WAITING;
                        gateAllowed=null;
                        originalGate=null;
                        inputSeen=false;
                    }
                    enabled=active;
                    if(!enabled) removeAddedAllowlist();
                    smart=next;
                    context.getSharedPreferences("com.xiaobuIME.material",0).edit()
                            .putString("profiles",config).putBoolean(Policy.CUSTOM,custom).putInt(Policy.RGB,rgb)
                            .putInt(Policy.ALPHA,alpha).putInt(Policy.BLUR,blur)
                            .putBoolean(Policy.ENABLED,enabled).putBoolean(Policy.SMART,smart).apply();
                    if(diag.active()) diag.event("INFO","同步设置 总开关="+enabled+" 智能圆角="+smart+" 自定义="+custom
                            +" 样式范围=全局 RGB="+rgb+" 不透明度="+alpha+" 半径="+blur+"（-1 为原生）");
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
                data.putString("allowlist", allowlistStatus);
                if(state==Policy.LOADED && material!=null) {
                    try {
                        readTheme(data);
                        if(inputSeen || latest!=Policy.WAITING) inspect(data);
                    } catch(ReflectiveOperationException | RuntimeException | LinkageError e) { diag.failure("材质状态读取",e); }
                }
                if(reply!=null) reply.send(state, data);
            } catch (RuntimeException ignored) { diag.failure("通信处理",ignored); }
        }
    }
}
