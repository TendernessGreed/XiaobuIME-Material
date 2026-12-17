package com.xiaobuIME.material;

import android.app.BroadcastOptions;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import java.util.*;
import java.util.concurrent.*;

// 宿主只接收签名保护的配置。记录内容由固定诊断字段组成，不传递编辑器对象。
final class Diagnostics {
    static final String ACTION=Policy.MODULE+".DIAGNOSTICS", SESSION="diag_session",
            UNTIL="diag_until", BOOT="diag_boot";
    static final long DURATION=30*60*1000L;
    static int boot(Context context) {
        return Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
    }
    static long remaining(Context context,SharedPreferences prefs) {
        long left=prefs.getLong(UNTIL,0)-SystemClock.elapsedRealtime();
        return left>0 && left<=DURATION && boot(context)==prefs.getInt(BOOT,-2) ? left : 0;
    }
    static Intent attach(Context c,Intent intent,SharedPreferences prefs) {
        return intent.putExtra(UNTIL,remaining(c,prefs)>0?prefs.getLong(UNTIL,0):0)
                .putExtra(SESSION,prefs.getString(SESSION,""));
    }

    // 以下文件操作只在设置应用进程运行。清空时换会话，拒绝清空前仍在途的旧批次。
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static volatile boolean writeFailed;
    static void record(Context c,String level,String message) {
        SharedPreferences prefs=c.getSharedPreferences("settings",0);
        if(remaining(c,prefs)>0) receive(c,prefs.getString(SESSION,""),LogStore.line(level,message),null);
    }
    static void receive(Context c,String session,String text,BroadcastReceiver.PendingResult pending) {
        Context app=c.getApplicationContext();
        IO.execute(()->{
            try {
                SharedPreferences p=app.getSharedPreferences("settings",0);
                if(session!=null && !session.isEmpty() && session.equals(p.getString(SESSION,""))
                        && text!=null && text.length()<=24000)
                    new LogStore(app.getFilesDir()).append(text);
            } catch(Exception e) { writeFailed=true; }
            finally { if(pending!=null) pending.finish(); }
        });
    }

    private final Handler main=new Handler(Looper.getMainLooper());
    private final StringBuilder queue=new StringBuilder();
    private final Map<String,Long> recent=new LinkedHashMap<>();
    private volatile long until;
    private String session="";
    private Context app;
    private boolean scheduled;
    private volatile boolean sendFailed;
    volatile String hooks="等待扫描", framework="未知", error="";
    boolean active() { return SystemClock.elapsedRealtime()<until; }
    synchronized void configure(Context c,Intent i,Bundle reply) {
        long deadline=i.getLongExtra(UNTIL,0);
        String id=i.getStringExtra(SESSION);
        if(id==null) id="";
        if(!session.equals(id) || until!=deadline) {
            if(!session.equals(id)) queue.setLength(0);
            else flush();
            session=id;
            recent.clear();
            app=c.getApplicationContext();
            until=deadline-SystemClock.elapsedRealtime()<=DURATION && !id.isEmpty()?deadline:0;
            sendFailed=false;
            if(active()) {
                event("INFO","输入法服务已接入，诊断会话开始 PID="+android.os.Process.myPid()+" "+hooks);
                if(!error.isEmpty()) event("WARN",error);
            }
        }
        reply.putInt("diagPid",android.os.Process.myPid());
        reply.putString("diagFramework",framework);
        reply.putString("diagHooks",hooks);
        reply.putString("diagError",error);
        reply.putBoolean("diagActive",active());
        reply.putBoolean("diagFail",sendFailed);
    }
    void failure(String label,Throwable e) {
        error=label+" "+LogStore.failure(e);
        event("ERROR",error);
    }
    synchronized void event(String level,String message) {
        if(!active() || queue.length()>18000) return;
        long now=SystemClock.elapsedRealtime();
        Long last=recent.get(message);
        if(last!=null && now-last<1000) return;
        if(recent.size()>=100) recent.remove(recent.keySet().iterator().next());
        recent.put(message,now);
        queue.append(LogStore.line(level,message)).append('\n');
        if(!scheduled) { scheduled=true; main.postDelayed(this::flush,350); }
    }
    synchronized void flush() {
        scheduled=false;
        if(queue.length()==0) return;
        try {
            Intent batch=new Intent(ACTION).setClassName(Policy.MODULE,Policy.MODULE+".CornerSettings")
                    .putExtra(SESSION,session).putExtra("batch",queue.toString());
            app.sendBroadcast(batch,Policy.PERMISSION,
                    BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
        } catch(RuntimeException e) { sendFailed=true; }
        queue.setLength(0);
    }
}
