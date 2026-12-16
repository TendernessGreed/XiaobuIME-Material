package com.xiaobuIME.material

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.switch.Switch
import com.itos.coui.theme.CouiTheme

private const val SMART_NOTE = "依据场景自适应输入法圆角。\n搜索场景使用圆角，多行编辑场景使用小圆角。\n聊天、评论和未知场景使用直角。\n可能存在适配问题。"
private val Blue = Color(0xFF0085FF)
private val Green = Color(0xFF09B553)
private val Amber = Color(0xFFDB8200)
private val Card = RoundedCornerShape(24.dp)
private data class Status(val name:String="正在连接…", val note:String="正在检查小布输入法进程。", val color:Color=Blue,
                          val connected:Boolean=false, val warning:Boolean=false)

class StatusActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("settings",0) }
    private val icon by lazy { ComponentName(this, "$packageName.Launcher") }
    private var enabled by mutableStateOf(true)
    private var smart by mutableStateOf(Policy.SMART_DEFAULT)
    private var desktop by mutableStateOf(true)
    private var status by mutableStateOf(Status())
    private var outcome by mutableStateOf("")
    private var requested by mutableLongStateOf(0L)
    private var start by mutableLongStateOf(0L)
    private var target by mutableLongStateOf(0L)
    private var previous = 0L
    private var generation = 0
    private var host:String? = null
    private var dark by mutableStateOf(false)
    private val ink get() = if (dark) Color.White else Color(0xFF191A1C)
    private val muted get() = if (dark) Color(0xFFACACB4) else Color(0xFF6C7079)
    private val paper get() = if (dark) Color(0xFF202123) else Color.White

    override fun onCreate(saved:Bundle?) {
        super.onCreate(saved)
        enableEdgeToEdge()
        enabled=prefs.getBoolean(Policy.ENABLED,true)
        smart=prefs.getBoolean(Policy.SMART,Policy.SMART_DEFAULT)
        desktop=packageManager.getComponentEnabledSetting(icon)!=PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        host=try { packageManager.getPackageInfo(Policy.HOST, PackageManager.PackageInfoFlags.of(0L)).versionName ?: "未知版本" }
            catch (_:PackageManager.NameNotFoundException) { null }
        dark=resources.configuration.isNightModeActive
        setContent { CouiTheme(darkTheme=dark) { Screen() } }
    }

    private fun refresh() {
        if (host==null) return
        main.removeCallbacks(poll)
        poll.run()
    }

    // 只接受当前轮次的回复，超时后禁用重启。
    private val poll = object:Runnable {
        override fun run() {
            val id=++generation
            val timeout=Runnable {
                if (id==generation) {
                    start=0
                    status=Status("未连接","请核对 LSPosed 作用域并调出小布输入法。",Amber)
                }
            }
            val reply=object:ResultReceiver(main) {
                override fun onReceiveResult(code:Int,data:Bundle?) {
                    if (id!=generation || data==null) return
                    main.removeCallbacks(timeout)
                    start=data.getLong("start")
                    if (Policy.replaced(previous,requested,start)) {
                        requested=0
                        outcome="已确认小布输入法新进程接入。"
                    }
                    status=when {
                        !data.containsKey(Policy.ENABLED) -> Status("模块待更新","请重启小布输入法以应用新版设置。",Amber,true)
                        !enabled -> Status("通透材质已关闭","小布输入法将使用原生效果。",muted,true)
                        code==Policy.SCANNING -> Status("正在识别","正在检查材质接口。",Blue,true)
                        code!=Policy.LOADED -> Status("未工作","未找到匹配的材质接口。",Amber,true)
                        else -> {
                            val note=when {
                                !data.containsKey("material") -> "等待输入法返回材质状态"
                                data.getBoolean("material") -> "通透材质已开启"
                                else -> "通透材质未开启"
                            }
                            Status("模块运行中",note,Green,true,!data.getBoolean("cornersReady"))
                        }
                    }
                }
            }
            main.postDelayed(timeout,1500)
            sendBroadcast(Intent(Policy.ACTION).setPackage(Policy.HOST)
                .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY or Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(Policy.ENABLED,enabled).putExtra(Policy.SMART,smart).putExtra("reply",reply))
            main.postDelayed(this,2000)
        }
    }

    private fun restart() {
        val expected=target
        target=0
        if (start==0L || start!=expected || requested!=0L) {
            outcome="连接已变化，请重新确认输入法状态。"
            return
        }
        previous=start
        requested=SystemClock.elapsedRealtime()
        outcome="正在等待新进程接入。如未自动弹出，请点输入测试框。"
        sendBroadcast(Intent(Policy.RESTART).setPackage(Policy.HOST)
            .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY or Intent.FLAG_RECEIVER_FOREGROUND)
            .putExtra("start",start).putExtra("requested",requested))
        main.postDelayed(expire,12000)
    }
    private val expire=Runnable {
        if (requested!=0L && SystemClock.elapsedRealtime()-requested>=12000) {
            requested=0
            outcome="尚未确认新进程，请调出一次小布输入法。"
        }
    }
    override fun onResume() {
        super.onResume()
        if (requested!=0L) main.postDelayed(expire,(requested+12000-SystemClock.elapsedRealtime()).coerceAtLeast(0))
        if (host==null) status=Status("未工作","请先安装小布输入法。",Amber)
        else refresh()
    }
    override fun onPause() {
        generation++
        main.removeCallbacksAndMessages(null)
        start=0
        super.onPause()
    }

    @Composable private fun Label(value:String,size:Int=16,color:Color=ink,bold:Boolean=false,mod:Modifier=Modifier) {
        BasicText(value,mod,style=TextStyle(color=color,fontSize=size.sp,lineHeight=(size*1.4).sp,
            fontWeight=if(bold) FontWeight.Bold else FontWeight.Normal))
    }
    @Composable private fun DividerLine() {
        Spacer(Modifier.fillMaxWidth().height(0.6.dp).background(ink.copy(alpha=.12f)))
    }
    @Composable private fun Detail(key:String,value:String,color:Color=muted) {
        DividerLine()
        Row(Modifier.fillMaxWidth().heightIn(min=42.dp),verticalAlignment=Alignment.CenterVertically) {
            Label(key,mod=Modifier.weight(1f))
            Label(value,14,color)
        }
    }
    @Composable private fun Panel() {
        val base=paper
        val cyan=if(dark) Color(0xFF163E53) else Color(0xFFD6F3FF)
        val violet=if(dark) Color(0xFF393556) else Color(0xFFE3DFFF)
        Column(Modifier.fillMaxWidth().clip(Card).drawBehind {
            drawRect(base)
            drawRect(Brush.radialGradient(listOf(cyan,cyan.copy(alpha=0f)),Offset(size.width*.58f,0f),size.width*.52f))
            drawRect(Brush.radialGradient(listOf(violet,violet.copy(alpha=0f)),Offset(size.width,0f),size.width*.48f))
        }.padding(horizontal=16.dp).padding(bottom=4.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal=3.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end=6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(16.dp).background(status.color.copy(alpha=.13f),CircleShape),contentAlignment=Alignment.Center) {
                            Spacer(Modifier.size(9.dp).background(status.color,CircleShape))
                        }
                        Spacer(Modifier.width(6.dp))
                        Label(status.name,21,ink,true)
                    }
                    Spacer(Modifier.height(5.dp))
                    Label(status.note,14,muted)
                }
                Image(painterResource(R.mipmap.shortcut),null,Modifier.size(64.dp).shadow(7.dp,RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)))
            }
            Detail("LSPosed 模块",if(status.connected) "已启用" else "未确认",if(status.connected) Green else muted)
            Detail("小布输入法",host ?: "未安装")
        }
    }
    @Composable private fun Section(name:String) {
        Label(name,12,muted,mod=Modifier.padding(start=16.dp,top=14.dp,bottom=8.dp))
    }
    private var inputBounds = Rect.Zero
    @Composable private fun InputTest() {
        var value by remember { mutableStateOf("") }
        BasicTextField(value,{value=it},singleLine=true,textStyle=TextStyle(color=ink,fontSize=16.sp),
            cursorBrush=SolidColor(Blue),modifier=Modifier.fillMaxWidth().background(paper,Card)
                .onGloballyPositioned { inputBounds=it.boundsInRoot() },
            decorationBox={ field ->
                Row(Modifier.heightIn(min=56.dp).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    val tint=muted
                    Canvas(Modifier.size(22.dp,16.dp)) {
                        drawRoundRect(tint,Offset(1.dp.toPx(),1.dp.toPx()),Size(20.dp.toPx(),14.dp.toPx()),
                            CornerRadius(3.dp.toPx()),style=androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                        for (i in 0..3) for (j in 0..1)
                            drawCircle(tint,.9.dp.toPx(),Offset((5+4*i).dp.toPx(),(5+3*j).dp.toPx()))
                        drawLine(tint,Offset(6.dp.toPx(),11.dp.toPx()),Offset(16.dp.toPx(),11.dp.toPx()),1.5.dp.toPx(),StrokeCap.Round)
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart) {
                        if(value.isEmpty()) Label("点此呼出输入法",16,muted)
                        field()
                    }
                }
            })
    }
    @Composable private fun Setting(name:String,checked:Boolean,active:Boolean=true,change:(Boolean)->Unit) {
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
            Label(name,16,if(active) ink else muted,mod=Modifier.weight(1f).clickable(enabled=active){ change(!checked) }.padding(vertical=13.dp))
            Switch(checked=checked,onCheckedChange=change,enabled=active)
        }
    }
    @Composable private fun Screen() {
        val ready=start!=0L && requested==0L
        val focus=LocalFocusManager.current
        // 只观察外部轻触，不拦截开关操作或页面滚动。
        Box(Modifier.fillMaxSize().pointerInput(focus) {
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                if (!inputBounds.contains(down.position)) {
                    while (true) {
                        val point=awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                        if ((point.position-down.position).getDistance()>viewConfiguration.touchSlop) break
                        if (!point.pressed) {
                            if (!inputBounds.contains(point.position)) focus.clearFocus()
                            break
                        }
                    }
                }
            }
        }.background(if(dark) Color(0xFF101012) else Color(0xFFF0F1F3))
            .safeDrawingPadding().imePadding(),contentAlignment=Alignment.TopCenter) {
            Column(Modifier.widthIn(max=580.dp).fillMaxWidth().verticalScroll(rememberScrollState(),overscrollEffect=null).padding(start=16.dp,end=16.dp,bottom=24.dp)) {
                Label(getString(R.string.name),25,ink,true,Modifier.padding(start=8.dp,top=10.dp))
                Label(getString(R.string.description),13,muted,mod=Modifier.padding(start=8.dp,top=5.dp,bottom=15.dp))
                Panel()
                Section("输入测试")
                InputTest()
                Section("模块设置")
                Column(Modifier.fillMaxWidth().background(paper,Card).padding(horizontal=16.dp)) {
                    Setting("启用通透材质",enabled) {
                        enabled=it
                        prefs.edit().putBoolean(Policy.ENABLED,it).apply()
                        refresh()
                    }
                    DividerLine()
                    Setting("智能圆角适配（Beta）",smart,enabled) {
                        smart=it
                        prefs.edit().putBoolean(Policy.SMART,it).apply()
                        refresh()
                    }
                    Label(when { !enabled -> "开启通透材质后可用。"; smart -> SMART_NOTE; else -> "第三方应用中的全宽键盘统一使用直角。" },
                        13,muted,mod=Modifier.padding(bottom=14.dp))
                    if(status.warning && enabled) Label("当前版本未识别到键盘圆角，暂时沿用原生样式。",13,Amber,mod=Modifier.padding(bottom=12.dp))
                    DividerLine()
                    Setting("显示桌面图标",desktop) {
                        packageManager.setComponentEnabledSetting(icon,if(it) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP)
                        desktop=it
                    }
                    Label("需关闭LSPosed设置中“强制显示桌面图标”。",13,muted)
                    Label(if(desktop) "关闭后，仍可从LSPosed的模块设置进入。" else "桌面图标已隐藏，可从LSPosed的模块设置进入。",
                        13,muted,mod=Modifier.padding(bottom=14.dp))
                }
                Button(modifier=Modifier.padding(horizontal=12.dp).padding(top=22.dp).fillMaxWidth().heightIn(min=48.dp),
                    onClick={target=start},enabled=ready,style=CouiButtonStyle.Primary) { Label("重启小布输入法",16,Color.White,true) }
                val tip=if(outcome.isNotEmpty()) outcome else if(!ready) "连接小布输入法后即可重启。" else ""
                if(tip.isNotEmpty()) Label(tip,13,muted,mod=Modifier.padding(horizontal=16.dp,vertical=6.dp))
            }
        }
        if(target!=0L) Dialog(onDismissRequest={target=0}) {
            Column(Modifier.background(paper,Card).padding(22.dp)) {
                Label("重启小布输入法？",20,ink,true)
                Label("即将重启小布输入法，未提交的文字可能会丢失。",15,muted,mod=Modifier.padding(vertical=16.dp))
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Button(modifier=Modifier.weight(1f),onClick={target=0}) { Label("取消") }
                    Button(modifier=Modifier.weight(1f),onClick={restart()},style=CouiButtonStyle.Primary) { Label("重启",16,Color.White,true) }
                }
            }
        }
    }
}

