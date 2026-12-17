package com.xiaobuIME.material;

import android.content.*;
import android.os.ResultReceiver;

// 输入法进程冷启动时补发设置。只发送给固定宿主，不使用请求方提供的目标或数据。
public final class CornerSettings extends BroadcastReceiver {
    static Intent style(Context context,Intent intent,SharedPreferences options) {
        return Diagnostics.attach(context,intent,options).putExtra(Policy.FORCE,options.getBoolean(Policy.FORCE,false))
                .putExtra(Policy.CUSTOM,options.getBoolean(Policy.CUSTOM,Policy.CUSTOM_DEFAULT))
                .putExtra(Policy.GLOBAL,options.getBoolean(Policy.GLOBAL,Policy.GLOBAL_DEFAULT))
                .putExtra(Policy.RGB,options.getInt(Policy.RGB,-1))
                .putExtra(Policy.ALPHA,options.getInt(Policy.ALPHA,-1))
                .putExtra(Policy.BLUR,options.getInt(Policy.BLUR,-1));
    }
    @Override public void onReceive(Context context, Intent intent) {
        if (Diagnostics.ACTION.equals(intent.getAction())) {
            if (!Policy.HOST.equals(getSentFromPackage())) return;
            SharedPreferences p=context.getSharedPreferences("settings",0);
            if (Diagnostics.remaining(context,p)==0) return;
            String session=intent.getStringExtra(Diagnostics.SESSION);
            if (session==null || !session.equals(p.getString(Diagnostics.SESSION,""))) return;
            Diagnostics.receive(context,session,intent.getStringExtra("batch"),goAsync());
            return;
        }
        if (!Policy.SYNC.equals(intent.getAction())) return;
        SharedPreferences options=context.getSharedPreferences("settings",0);
        context.sendBroadcast(style(context,new Intent(Policy.ACTION).setPackage(Policy.HOST),options)
                .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                .putExtra(Policy.ENABLED,options.getBoolean(Policy.ENABLED,true))
                .putExtra(Policy.SMART,options.getBoolean(Policy.SMART,Policy.SMART_DEFAULT)).putExtra("reply",new ResultReceiver(null)));
    }
}
