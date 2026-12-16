package com.xiaobuIME.material;

import android.content.*;
import android.os.ResultReceiver;

// 输入法进程冷启动时补发设置。只发送给固定宿主，不使用请求方提供的目标或数据。
public final class CornerSettings extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Policy.SYNC.equals(intent.getAction())) return;
        SharedPreferences options=context.getSharedPreferences("settings",0);
        context.sendBroadcast(new Intent(Policy.ACTION).setPackage(Policy.HOST)
                .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                .putExtra(Policy.ENABLED,options.getBoolean(Policy.ENABLED,true))
                .putExtra(Policy.SMART,options.getBoolean(Policy.SMART,Policy.SMART_DEFAULT)).putExtra("reply",new ResultReceiver(null)));
    }
}
