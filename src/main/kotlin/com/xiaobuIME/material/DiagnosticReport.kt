package com.xiaobuIME.material

import android.content.Context
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.view.WindowManager
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*

internal fun logName()="XiaobuMaterial_"+BuildConfig.VERSION_NAME+"_"+
    SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(Date())+".log"

private fun flag(value:Boolean?)=when(value){true->"是";false->"否";null->"未知"}
private fun Bundle?.flagAt(key:String)=flag(this?.takeIf { it.containsKey(key) }?.getBoolean(key))
private fun color(value:Int)=if(value<0) "跟随主题" else "#%06X".format(value)

private fun colorOS():String {
    for(key in listOf("ro.build.version.oplusrom","ro.build.version.opporom")) {
        val value=runCatching {
            ProcessBuilder("/system/bin/getprop",key).start().inputStream.bufferedReader().use { it.readLine() }
        }.getOrNull()?.trim()
        if(!value.isNullOrEmpty()) return value.take(80)
    }
    return "未知"
}

internal fun Context.diagnosticReport(data:Bundle?,state:Int):String=buildString {
    val prefs=getSharedPreferences("settings",0)
    appendLine("小布输入法通透材质 V${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    appendLine(SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z",Locale.ROOT).format(Date()))
    appendLine("\n【设备与框架】")
    appendLine("品牌 / 型号：${Build.BRAND} / ${Build.MODEL}")
    appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})  ColorOS：${colorOS()}")
    appendLine("系统构建：${Build.DISPLAY} · ${Build.VERSION.INCREMENTAL}")
    appendLine("架构：${Build.SUPPORTED_ABIS.joinToString()}")
    appendLine("框架：${data?.getString("diagFramework") ?: "未收到宿主信息"}（模块目标 API 102）")
    appendLine("当前跨窗口模糊可用："+flag(runCatching {
        getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
    }.getOrNull()))
    appendLine("系统禁用窗口模糊："+when(Settings.Global.getInt(contentResolver,"disable_window_blurs",-1)){
        0->"否";1->"是";else->"未设置或不可读"
    })
    appendLine("\n【输入法安装环境】")
    appendLine("包名：${Policy.HOST}")
    val defaultIme=runCatching { Settings.Secure.getString(contentResolver,Settings.Secure.DEFAULT_INPUT_METHOD) }.getOrNull()
    appendLine("当前为默认输入法："+flag(defaultIme?.substringBefore('/')?.equals(Policy.HOST)))
    runCatching {
        val info=packageManager.getPackageInfo(Policy.HOST,PackageManager.GET_SIGNING_CERTIFICATES)
        val ai=requireNotNull(info.applicationInfo)
        val path=ai.sourceDir
        val partition=path.split('/').getOrNull(1)?.takeIf { it in setOf("system","vendor","product","system_ext","data","odm","my_product") }
        appendLine("版本：${info.versionName}")
        appendLine("系统应用："+flag(ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM!=0))
        appendLine("更新后的系统应用："+flag(ai.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP!=0))
        appendLine("安装分区：${partition ?: "其他"}")
        val privileged=runCatching { ai.javaClass.getMethod("isPrivilegedApp").invoke(ai) as Boolean }.getOrNull()
        appendLine("特权应用："+flag(privileged)+(if(path.contains("/priv-app/")) "（位于 priv-app）" else ""))
        val digests=info.signingInfo?.apkContentsSigners?.map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }
        appendLine("签名 SHA-256：${digests?.joinToString() ?: "未知"}")
    }.onFailure { appendLine("安装信息不可用："+it.javaClass.simpleName) }
    appendLine("\n【连接与接口】")
    appendLine("进程通信："+if(data==null) "未连接，不能据此判定未启用" else "已收到响应")
    appendLine("输入法服务接入 / 状态接收器："+if(data==null) "未知" else "已接入")
    if(data!=null && !data.containsKey("diagPid")) appendLine("旧版宿主尚未重启，诊断信息不完整")
    appendLine("PID：${data?.takeIf { it.containsKey("diagPid") }?.getInt("diagPid") ?: "未知"}  启动时间（开机后 ms）：${data?.getLong("start") ?: "未知"}")
    appendLine("主接口："+when(state){Policy.LOADED->"已接入";Policy.FAILED->"匹配或安装失败";Policy.SCANNING->"识别中";else->"未知"})
    appendLine(data?.getString("diagHooks") ?: "尚无 DEX 扫描结果")
    appendLine("状态查询=${data.flagAt("diagCheck")}  圆角=${data.flagAt("cornersReady")}  轮廓=${data.flagAt("diagEdge")}")
    appendLine("setMaterialParams / setBlurRadius 已接入=${data.flagAt("styleReady")}  setBlurParams 观测=${data.flagAt("diagParams")}")
    appendLine("宿主记录已开启=${data.flagAt("diagActive")}  发送异常=${data.flagAt("diagFail")}  存储异常=${flag(Diagnostics.writeFailed)}")
    appendLine("\n【原生材质启用条件】")
    appendLine(data?.getString("conditions") ?: "尚未取得内部条件，请重启输入法后复现。")
    data?.getString("conditions")?.let { appendLine(it) }
    appendLine("上次准入："+when(data?.getInt("latest")){
        Policy.EXTENDED->"模块放行";Policy.ORIGINAL->"沿用原判";else->"尚未判断"
    })
    appendLine("输入法内部材质开启："+data.flagAt("material")+"（无法确认最终屏幕渲染）")
    appendLine("宿主原生模糊应用名单："+(data?.getString("allowlist") ?: "尚未检查"))
    data?.getString("diagError")?.takeIf { it.isNotBlank() }?.let { appendLine("最近异常：$it") }
    appendLine("\n【当前配置】")
    appendLine("启用全局通透材质=${prefs.getBoolean(Policy.ENABLED,Policy.ENABLED_DEFAULT)}  智能圆角=${prefs.getBoolean(Policy.SMART,true)}")
    appendLine("自定义=${prefs.getBoolean(Policy.CUSTOM,Policy.CUSTOM_DEFAULT)}  全局=${prefs.getBoolean(Policy.GLOBAL,Policy.GLOBAL_DEFAULT)}")
    appendLine("底色=${color(prefs.getInt(Policy.RGB,-1))}")
    for((key,original,unit) in listOf(Triple(Policy.ALPHA,"nativeAlpha","%"),Triple(Policy.BLUR,"nativeBlur","px"))) {
        val before=data?.getInt(original,-1)?.takeIf { it>=0 }?.let { "$it$unit" } ?: "未知"
        val user=prefs.getInt(key,-1).takeIf { it>=0 }?.let { "$it$unit" } ?: "跟随原生"
        appendLine((if(key==Policy.ALPHA) "不透明度" else "模糊半径")+" 原生=$before 设置=$user")
    }
    appendLine("日志记录剩余秒数："+Diagnostics.remaining(this@diagnosticReport,prefs)/1000)
    appendLine("事件来自模块自身，不包含完整框架日志。")
}
