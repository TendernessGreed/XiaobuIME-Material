package com.xiaobuIME.material

import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.asCoroutineDispatcher
import android.graphics.ImageDecoder
import android.util.AtomicFile
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar
import com.itos.coui.backdrop.drawCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.slider.Slider
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.*
import androidx.compose.foundation.gestures.scrollBy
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
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.itos.coui.theme.CouiTheme

private val Blue = Color(0xFF0085FF)
private val Green = Color(0xFF09B553)
private val Amber = Color(0xFFDB8200)
private val Card = RoundedCornerShape(24.dp)
private data class Status(val name:String="正在连接…", val note:String?="正在检查小布输入法进程。", val color:Color=Blue,
                          val connected:Boolean=false, val warning:Boolean=false)

class StatusActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("settings",0) }
    private val icon by lazy { ComponentName(this, "$packageName.Launcher") }
    private var enabled by mutableStateOf(true)
    private var smart by mutableStateOf(Policy.SMART_DEFAULT)
    private var custom by mutableStateOf(Policy.CUSTOM_DEFAULT)
    private var mode by mutableIntStateOf(0)
    private val profiles=List(3) { List(StyleRules.COUNT){-1}.toMutableStateList() }
    private val current get()=profiles[mode]
    private var rgb:Int
        get()=current[0]
        set(value){current[0]=value}
    private var opacity:Int
        get()=current[1]
        set(value){current[1]=value}
    private var blurRadius:Int
        get()=current[2]
        set(value){current[2]=value}
    private var radii by mutableStateOf(StyleRules.DEFAULT_CORNERS.toList())
    private var keysEnabled by mutableStateOf(true)
    private var keyMode by mutableIntStateOf(0)
    private val keyValues get()=profiles[keyMode]
    private var pickingText by mutableStateOf(false)
    private fun readProfiles() {
        val obj=StyleRules.parse(prefs.getString("profiles","")?:"")
        mode=obj.optInt("mode",0).coerceIn(0,2)
        profiles.forEachIndexed { i,values ->
            val a=obj.optJSONArray("p$i")
            values.indices.forEach { n ->
                values[n]=a?.optInt(n,-1) ?: when(n) {
                    0 -> prefs.getInt(Policy.RGB,-1)
                    1 -> prefs.getInt(Policy.ALPHA,-1)
                    2 -> prefs.getInt(Policy.BLUR,-1)
                    else -> -1
                }
            }
        }
        obj.optJSONArray("r")?.let { a->radii=List(5){a.optInt(it,radii[it])} }
        keysEnabled=obj.optBoolean("keysEnabled",custom)
        keyMode=obj.optInt("keyMode",mode).coerceIn(0,2)
        profiles.forEach { values ->
            values[4]=-1 // 兼容旧版配置，按下反馈恢复原生。
            for(i in 10..12) values[i]=values[9]
        }

    }
    private fun packProfiles():String {
        val obj=JSONObject().put("mode",mode).put("r",JSONArray(radii))
        profiles.forEachIndexed { i,values -> obj.put("p$i",JSONArray(values)) }
        return obj.put("keyMode",keyMode).put("keysEnabled",keysEnabled).toString()

    }
    private val cornerSheet=mutableStateOf(false)

    private val stops=listOf(-1,0,4,8,12,16,20,24,28,32)

    @Composable private fun Seg(labels:List<String>,selected:Int,change:(Int)->Unit) {
        SegmentedControl(Modifier.fillMaxWidth().keepInputFocus().padding(vertical=12.dp),
            labels=labels,selectedIndex=selected,onSelected=change)
    }
    @Composable private fun LinkRow(title:String,note:String="",action:()->Unit) {
        Row(Modifier.fillMaxWidth().clickable(interactionSource=null,indication=null,onClick=action).heightIn(min=54.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Label(title,mod=Modifier.weight(1f))
            Label(note,14,muted)
            Label("  〉",14,muted)
        }
    }

    @Composable private fun EditorSheet(visible:MutableState<Boolean>,title:String,reset:(()->Unit)?=null,
        done:()->Unit,body:@Composable ColumnScope.()->Unit) {
        BottomSheet(visible=visible,titleContent={ Text(text=title,kind=CouiTextKind.SheetTitle) },
            leadingButton=CouiSheetButton(onClick={ if(reset==null) visible.value=false else reset() },
                label=if(reset==null)"取消" else "恢复默认",enabled=visible.value),
            trailingButton=CouiSheetButton(onClick={ done();saveStyle();visible.value=false },label="完成",enabled=visible.value)) {
            Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=8.dp),content=body)
        }
    }
    @Composable private fun CornerPanel() {
        var draft by remember(cornerSheet.value){mutableStateOf(radii)}
        EditorSheet(cornerSheet,"自定义圆角",{draft=StyleRules.DEFAULT_CORNERS.toList()},{radii=draft}) {
            listOf("搜索场景","多行编辑","聊天评论","未知场景","系统应用").forEachIndexed { i,title ->
                val value=draft[i]
                Detail(title,when(value){ -1->"原生";0->"直角";else->"$value dp" },Blue)
                Slider(Modifier.fillMaxWidth().semantics {contentDescription=title},
                    stops.indexOf(value).coerceAtLeast(0).toFloat(),{ pos->
                        draft=draft.toMutableList().apply { this[i]=stops[pos.roundToInt().coerceIn(stops.indices)] }
                    },valueRange=0f..stops.lastIndex.toFloat(),steps=stops.size-2,showTickMarks=true)
            }
            Box(Modifier.fillMaxWidth().padding(vertical=12.dp),contentAlignment=Alignment.Center){
                Label("悬浮键盘保留原生圆角。",13,muted)
            }
        }
    }
    private fun setInk(value:Int) {
        for(i in 9..12) keyValues[i]=value
        saveStyle()
    }
    @Composable private fun KeyColor() {
        val v=keyValues[9]
        Row(Modifier.fillMaxWidth().padding(top=14.dp),verticalAlignment=Alignment.CenterVertically) {
            Label("文字颜色",mod=Modifier.weight(1f))
            Label(if(v<0)"跟随主题" else "#%06X".format(v),14,muted)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().keepInputFocus().padding(bottom=12.dp)) {
            for(c in listOf(-1,0x191a1c,0xffffff,0x8a909e,0x0085ff,0x9876ef,0xe15a63,-2)) {
                val fill=when(c) {
                    -1->Brush.horizontalGradient(listOf(Color.White,Color.DarkGray))
                    -2->Brush.sweepGradient(listOf(Color.Red,Color.Yellow,Color.Green,Color.Blue,Color.Red))
                    else->SolidColor(Color(c or 0xff000000.toInt()))
                }
                Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).clickable {
                    if(c==-2){pickingText=true;picker=true} else setInk(c)
                }.border(if(v==c)2.dp else 1.dp,if(v==c)Blue else muted.copy(alpha=.2f),CircleShape)
                    .padding(3.dp).background(fill,CircleShape),contentAlignment=Alignment.Center) {
                    if(c==-2) Label("+",15,Color.White,true)
                }
            }
        }
    }

    @Composable private fun ExtraSlider(name:String,index:Int,original:Int,max:Int,unit:String,min:Int=0) {
        val value=keyValues[index].takeIf{it>=0}?:original
        SliderHeader(name,"$value$unit"){keyValues[index]=-1;saveStyle()}
        val discrete=index in StyleRules.RADIUS..StyleRules.Y
        NumericSlider(value-min,max-min,finished={saveStyle()},discrete=discrete) {
            keyValues[index]=it+min
            if(!main.hasCallbacks(pendingStyle)) main.postDelayed(pendingStyle,64)
        }
        Spacer(Modifier.height(8.dp))
    }
    @Composable private fun KeyBlocks(){
        Column(Modifier.fillMaxWidth().background(paper,Card).padding(horizontal=16.dp)) {
            KeyColor()
            DividerLine()

            ExtraSlider("不透明度",StyleRules.KEY,75,100,"%")
            DividerLine()
            ExtraSlider("按键大小",StyleRules.SIZE,100,110,"%",80)
            DividerLine()
            ExtraSlider("按键圆角",StyleRules.RADIUS,10,20," dp")
            DividerLine()
            ExtraSlider("横向间距",StyleRules.X,4,10," dp")
            DividerLine()
            ExtraSlider("纵向间距",StyleRules.Y,5,12," dp")
        }
    }

    private var nativeAlpha by mutableIntStateOf(-1)
    private var nativeBlur by mutableIntStateOf(-1)
    private var styleReady by mutableStateOf<Boolean?>(null)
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

    private val testFile by lazy { AtomicFile(java.io.File(filesDir,"test-background.png")) }
    private var testImage by mutableStateOf<ImageBitmap?>(null)
    private var loadingImage by mutableStateOf(false)
    private val selectImage=registerForActivityResult(PickVisualMedia()) { uri ->
        if(uri!=null) updateImage(uri)
    }

    // 只保留适合屏幕显示的副本，避免持有相册的长期访问权限。
    private fun updateImage(uri:android.net.Uri?=null,reset:Boolean=false) {
        if(loadingImage) return
        loadingImage=true
        lifecycleScope.launch {
            try {
                testImage=withContext(Dispatchers.IO) {
                    if(reset) {
                        testFile.delete()
                        return@withContext null
                    }
                    if(uri==null) {
                        if(!testFile.baseFile.exists()) return@withContext null
                        return@withContext testFile.openRead().use {
                            android.graphics.BitmapFactory.decodeStream(it)?.asImageBitmap()
                        }
                    }
                    val bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver,uri)) { decoder,info,_ ->
                        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                        val w=info.size.width
                        val h=info.size.height
                        val scale=minOf(1f,2560f/maxOf(w,h))
                        decoder.setTargetSize((w*scale).roundToInt().coerceAtLeast(1),(h*scale).roundToInt().coerceAtLeast(1))
                    }
                    val output=testFile.startWrite()
                    try {
                        check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output))
                        testFile.finishWrite(output)
                    } catch(e:Exception) {
                        testFile.failWrite(output)
                        throw e
                    }
                    bitmap.asImageBitmap()
                }
            } catch(e:kotlinx.coroutines.CancellationException) {
                throw e
            } catch(_:Exception) {
                android.widget.Toast.makeText(this@StatusActivity,"无法加载测试图，请重新选择。",android.widget.Toast.LENGTH_SHORT).show()
            } finally { loadingImage=false }
        }
    }

    override fun onCreate(saved:Bundle?) {
        super.onCreate(saved)
        enableEdgeToEdge()
        updateImage()
        logEnd=SystemClock.elapsedRealtime()+Diagnostics.remaining(this,prefs)
        enabled=prefs.getBoolean(Policy.ENABLED,Policy.ENABLED_DEFAULT)
        smart=prefs.getBoolean(Policy.SMART,Policy.SMART_DEFAULT)
        custom=prefs.getBoolean(Policy.CUSTOM,Policy.CUSTOM_DEFAULT)
        readProfiles()
        desktop=packageManager.getComponentEnabledSetting(icon)!=PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        host=try { packageManager.getPackageInfo(Policy.HOST, PackageManager.PackageInfoFlags.of(0L)).versionName ?: "未知版本" }
            catch (_:PackageManager.NameNotFoundException) { null }
        dark=resources.configuration.isNightModeActive
        setContent { CouiTheme(darkTheme=dark) { Screen() } }
    }

    private var diagnostics by mutableStateOf<Bundle?>(null)
    private var diagnosticState by mutableIntStateOf(-1)
    private var logDialog by mutableStateOf("")

    private val logIO=Diagnostics.IO.asCoroutineDispatcher()
    private val logFiles by lazy { LogStore(filesDir) }
    private val shareDir get()=java.io.File(cacheDir,"diagnostic-share")

    private fun notice(message:String) {
        android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_SHORT).show()
    }
    private fun logTask(block:suspend ()->Unit) {
        lifecycleScope.launch {
            try { block() }
            catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(e:Exception) { notice("操作失败（"+e.javaClass.simpleName+"），请检查文件或存储空间。") }
        }
    }
    private suspend fun snapshot():String {
        val data=diagnostics
        val code=diagnosticState
        return withContext(logIO) {
            val summary=diagnosticReport(data,code)
            summary+"\n【运行日志】\n"+logFiles.read().ifBlank { "暂无记录，请开启记录日志并复现问题。" }
        }
    }
    private val saveLog=registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if(uri!=null) logTask {
            val text=snapshot()
            withContext(Dispatchers.IO) {
                requireNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter(Charsets.UTF_8).use { it.write(text) }
            }
            notice("日志已保存")
        }
    }

    private fun shareLog()=logTask {
        val text=snapshot()
        val uri=withContext(logIO) {
            shareDir.mkdirs()
            shareDir.listFiles()?.forEach { it.delete() }
            val file=java.io.File(shareDir,logName())
            file.writeText(text,Charsets.UTF_8)
            androidx.core.content.FileProvider.getUriForFile(this@StatusActivity,"$packageName.logs",file)
        }
        val send=Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send,"分享诊断日志"))
    }

    private var logEnd by mutableLongStateOf(0)
    private fun changeLogging(on:Boolean) {
        val id=java.util.UUID.randomUUID().toString()
        val end=if(on) SystemClock.elapsedRealtime()+Diagnostics.DURATION else 0L
        prefs.edit().putLong(Diagnostics.UNTIL,end).putInt(Diagnostics.BOOT,Diagnostics.boot(this))
            .putString(Diagnostics.SESSION,id).apply()
        logEnd=end
        if(on) Diagnostics.record(this,"INFO","用户开启记录日志，最长 30 分钟")
        refresh()
    }

    @Composable private fun LogPanel() {
        var minutes by remember { mutableIntStateOf(0) }
        LaunchedEffect(logEnd) {
            while(true) {
                val left=Diagnostics.remaining(this@StatusActivity,prefs)
                minutes=((left+59999)/60000).toInt()
                if(left==0L) break
                kotlinx.coroutines.delay(minOf(left,10000L))
            }
        }
        val recording=minutes>0
        Section("调试")
        Column(Modifier.fillMaxWidth().background(paper,Card).padding(horizontal=16.dp)) {
            Setting("记录日志",recording) { changeLogging(it) }
            val hint=if(recording) "正在记录日志。${minutes}分钟后自动关闭，最多保留2MB。"
                else "开启后记录运行日志，30分钟后自动关闭。日志仅保存在本地，不记录输入内容。"
            Label(hint,13,muted,mod=Modifier.padding(bottom=14.dp))
            Row(Modifier.fillMaxWidth().padding(bottom=16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Button(Modifier.weight(1f),enabled=recording,onClick={logDialog="导出日志"}) { Label("导出日志",15,if(recording) ink else muted.copy(alpha=0.5f)) }
                Button(Modifier.weight(1f),onClick={logDialog="清空日志"}) { Label("清空日志",15) }
            }
        }
        LaunchedEffect(recording) { if(!recording && logDialog=="导出日志") logDialog="" }
        if(logDialog=="清空日志" || (recording && logDialog=="导出日志")) LogPopup()
    }
    @Composable private fun LogPopup() {
        val title=logDialog
        fun close() { logDialog="" }

        Dialog(onDismissRequest={close()}) {
            Column(Modifier.fillMaxWidth().heightIn(max=620.dp).background(paper,Card).padding(18.dp)) {
                Label(title,19,ink,true)
                Spacer(Modifier.height(12.dp))
                Label(if(title=="清空日志") "删除本地运行日志和分享缓存，并停止记录。已另存的文件不受影响。"
                    else "导出 UTF-8 .log 文件，包含设备型号、系统版本、输入法签名摘要、配置和运行记录。分享前请检查内容。",14,muted)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(Modifier.weight(1f),onClick={close()}) { Label("取消",14) }
                    if(title=="导出日志") Button(Modifier.weight(1f),onClick={close();shareLog()}) { Label("分享",14,Blue) }
                    Button(Modifier.weight(1f),onClick={
                        when(title) {
                            "清空日志" -> {
                                close()
                                changeLogging(false)
                                logTask {
                                    withContext(logIO) {
                                        logFiles.clear()
                                        shareDir.listFiles()?.forEach { check(it.delete() || !it.exists()) }
                                        Diagnostics.writeFailed=false
                                    }
                                    notice("已清空日志")
                                }
                            }

                            "导出日志" -> { close();saveLog.launch(logName()) }

                        }
                    },style=CouiButtonStyle.Primary) {
                        Label(when(title){"清空日志"->"清空";"导出日志"->"保存";else->"导出"},14,Color.White)
                    }
                }
            }
        }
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
                    if(diagnostics!=null || diagnosticState!=-2) Diagnostics.record(this@StatusActivity,"WARN","输入法进程通信超时")
                    diagnostics=null
                    diagnosticState=-2
                    start=0
                    status=Status("未连接","请核对 LSPosed 作用域并调出小布输入法。",Amber)
                }
            }
            val reply=object:ResultReceiver(main) {
                override fun onReceiveResult(code:Int,data:Bundle?) {
                    if (id!=generation || data==null) return
                    main.removeCallbacks(timeout)
                    if(start!=data.getLong("start") || code!=diagnosticState)
                        Diagnostics.record(this@StatusActivity,"INFO","收到宿主回复 状态码=$code PID="+data.getInt("diagPid"))
                    diagnostics=data
                    diagnosticState=code
                    start=data.getLong("start")
                    data.getInt("nativeAlpha",-1).takeIf { it in 0..100 }?.let { nativeAlpha=it }
                    data.getInt("nativeBlur",-1).takeIf { it>0 }?.let { nativeBlur=it }
                    styleReady=if(code==Policy.LOADED) data.getBoolean("styleReady") else null
                    if (Policy.replaced(previous,requested,start)) {
                        Diagnostics.record(this@StatusActivity,"INFO","已确认新进程接入")
                        requested=0
                        outcome="已确认小布输入法新进程接入。"
                    }
                    status=when {
                        !data.containsKey(Policy.ENABLED) -> Status("模块待更新","请重启小布输入法以应用新版设置。",Amber,true)
                        code==Policy.SCANNING -> Status("正在识别","正在检查材质接口。",Blue,true)
                        code!=Policy.LOADED -> Status("未工作","未找到匹配的材质接口。",Amber,true)
                        else -> Status("模块运行中",null,Green,true,!data.getBoolean("cornersReady"))
                    }
                }
            }
            main.postDelayed(timeout,1500)
            sendBroadcast(CornerSettings.style(this@StatusActivity,Intent(Policy.ACTION).setPackage(Policy.HOST),prefs)
                .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY or Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(Policy.ENABLED,enabled).putExtra(Policy.SMART,smart).putExtra("reply",reply))
            main.postDelayed(this,2000)
        }
    }

    private fun openKeyboardDetails() {
        val details=Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package",Policy.HOST,null))
        try { startActivity(details) }
        catch(_:android.content.ActivityNotFoundException) { notice("请在系统应用管理中找到小布输入法并强行停止。") }
        catch(_:SecurityException) { notice("无法打开应用信息，请在系统应用管理中手动操作。") }
    }

    private fun restart() {
        val expected=target
        target=0
        if (start==0L || start!=expected || requested!=0L) {
            outcome="连接已变化，请重新确认输入法状态。"
            return
        }
        Diagnostics.record(this,"INFO","向输入法发送重启请求")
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
            Diagnostics.record(this@StatusActivity,"WARN","重启确认超时")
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
        if(main.hasCallbacks(pendingStyle)) saveStyle()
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
        val info=diagnostics?.takeIf { diagnosticState==Policy.LOADED }
        val internal=info?.takeIf { it.containsKey("material") }?.getBoolean("material")
        val failed=enabled && internal==false
        val warn=failed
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
                    val note = status.note ?: if(warn) "请检查下方的材质设置。" else if (enabled) "小布输入法将使用通透材质。" else "小布输入法将使用默认材质。"
                    Label(note,14,muted)
                }
                Image(painterResource(R.mipmap.shortcut),null,Modifier.size(64.dp).shadow(7.dp,RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)))
            }
            Detail("LSPosed 模块",if(status.connected) "已启用" else "未确认",if(status.connected) Green else muted)
            Detail("小布输入法",host ?: "未安装")
            if(warn) {
                Column(Modifier.fillMaxWidth().padding(top=5.dp,bottom=12.dp)
                    .background(if(dark) Color(0xFF422E1F) else Color(0xFFFFF4E5),RoundedCornerShape(15.dp))
                    .padding(12.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    val warning=if(dark) Color(0xFFFFBD70) else Color(0xFF934900)
                    if(failed) Label("启用全局通透材质后通透材质仍未开启，请在「调试」中开启「记录日志」，复现问题后导出日志并反馈。",13,warning)
                }
            }
        }
    }
    @Composable private fun Section(name:String) {
        Label(name,12,muted,mod=Modifier.padding(start=16.dp,top=14.dp,bottom=8.dp))
    }
    private var picker by mutableStateOf(false)
    private val keepFocusAreas=mutableMapOf<Any,Rect>()

    // 小布输入法展示期间，调色和重置操作不应触发页面的空白处收键盘逻辑。
    @Composable private fun Modifier.keepInputFocus():Modifier {
        val key=remember { Any() }
        DisposableEffect(key) { onDispose { keepFocusAreas.remove(key) } }
        return onGloballyPositioned { keepFocusAreas[key]=it.boundsInRoot() }
    }

    private fun keepsFocus(point:Offset)=picker || boxes.any { it.contains(point) } ||
        keepFocusAreas.values.any { it.contains(point) }

    private val boxes=Array(3){Rect.Zero}
    private val testValues=Array(3){""}
    @Composable private fun InputTest(index:Int) {
        DisposableEffect(index) { onDispose { boxes[index]=Rect.Zero } }
        Section("输入测试")
        var value by remember { mutableStateOf(testValues[index]) }
        BasicTextField(value,{value=it;testValues[index]=it},singleLine=true,textStyle=TextStyle(color=ink,fontSize=16.sp),

            cursorBrush=SolidColor(Blue),modifier=Modifier.fillMaxWidth().background(paper,Card)
                .onGloballyPositioned { boxes[index]=it.boundsInRoot() },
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
        Row(Modifier.fillMaxWidth().keepInputFocus().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
            Label(name,16,if(active) ink else muted,mod=Modifier.weight(1f).clickable(interactionSource=null,indication=null,enabled=active){ change(!checked) }.padding(vertical=13.dp))
            Switch(checked=checked,onCheckedChange=change,enabled=active)
        }
    }
    @Composable private fun About() {
        val repository = getString(R.string.repository_url)
        Section("关于")
        Column(Modifier.fillMaxWidth().background(paper, Card).padding(horizontal=16.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min=52.dp), verticalAlignment=Alignment.CenterVertically) {
                Label("版本", mod=Modifier.weight(1f))
                Label("V" + BuildConfig.VERSION_NAME, 14, muted)
            }
            DividerLine()
            Column(Modifier.fillMaxWidth().clickable(interactionSource=null,indication=null,onClickLabel="打开 GitHub 仓库") {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(repository)))
                } catch (_: android.content.ActivityNotFoundException) {
                    android.widget.Toast.makeText(this@StatusActivity, "未找到可打开链接的应用", android.widget.Toast.LENGTH_SHORT).show()
                }
            }.padding(vertical=12.dp)) {
                Label("仓库地址")
                Label(repository, 13, Blue, mod=Modifier.padding(top=4.dp))
            }
        }
    }

    private val pendingStyle=Runnable { saveStyle() }
    private fun saveStyle() {
        main.removeCallbacks(pendingStyle)
        prefs.edit().putBoolean(Policy.CUSTOM,custom).putString("profiles",packProfiles())
            .putInt(Policy.RGB,profiles[0][0]).putInt(Policy.ALPHA,profiles[0][1])
            .putInt(Policy.BLUR,profiles[0][2]).apply()
        refresh()
    }

    // COUI 将非原始浮点值的回传视为外部设值并中止手势。仅显示和持久化时取整。
    @Composable private fun NumericSlider(value:Int,max:Int,finished:()->Unit={},discrete:Boolean=false,change:(Int)->Unit) {
        var position by remember { mutableFloatStateOf(value.toFloat()) }
        val shown=if(position.roundToInt()==value) position else value.toFloat()
        Slider(Modifier.fillMaxWidth().keepInputFocus(),shown,{
            position=it
            change(it.roundToInt())
        },valueRange=0f..max.toFloat(),steps=if(discrete) max-1 else 0,
            showTickMarks=discrete,onValueChangeFinished=finished)
    }

    @Composable private fun ResetButton(target:String,enabled:Boolean=true,slider:Boolean=false,onClick:()->Unit) {
        Box(Modifier.keepInputFocus().heightIn(min=48.dp).padding(top=if(slider)12.dp else 0.dp),contentAlignment=Alignment.Center) {
            Button(
                modifier=Modifier.widthIn(min=48.dp).heightIn(min=32.dp)
                    .semantics { contentDescription="重置$target" },
                enabled=enabled,
                onClick=onClick,
                style=CouiButtonStyle.Secondary,
                contentPadding=PaddingValues(horizontal=10.dp,vertical=2.dp),
            ) {
                Text(text="重置",kind=CouiTextKind.ItemSummary)
            }
        }
    }

    // 标题与数值下移，保留重置按钮和滑杆的完整触控区域。
    @Composable private fun SliderHeader(name:String,value:String,reset:()->Unit) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Label(name,mod=Modifier.weight(1f).padding(top=12.dp))
            Label(value,14,Blue,mod=Modifier.padding(top=12.dp))
            Spacer(Modifier.width(10.dp))
            ResetButton(name,slider=true,onClick=reset)
        }
    }

    @Composable private fun StyleSlider(name:String,current:Int,original:Int,max:Int,unit:String,change:(Int)->Unit) {
        val value=if(current>=0) current else original
        DividerLine()
        SliderHeader(name,"$value$unit") {
            change(-1)
            saveStyle()
        }
        NumericSlider(value.coerceIn(0,max),max,finished={saveStyle()}) {
            change(it)
            if(!main.hasCallbacks(pendingStyle)) main.postDelayed(pendingStyle,64)
        }
        Row(Modifier.fillMaxWidth().padding(bottom=12.dp),horizontalArrangement=Arrangement.SpaceBetween) {
            Label(if(max==100) "通透" else "清晰",12,muted)
            Label(if(max==100) "厚重" else "柔和",12,muted)
        }
    }

    @Composable private fun RestartButton(home:Boolean=false) {
        val ready=start!=0L && requested==0L
        val manual=home && host!=null && diagnosticState == -2 && start==0L && requested==0L
        Button(modifier=Modifier.padding(horizontal=if(home)12.dp else 0.dp)
            .padding(top=if(home)22.dp else 18.dp).fillMaxWidth().heightIn(min=48.dp),
            onClick={if(manual) openKeyboardDetails() else target=start},
            enabled=ready || manual,style=CouiButtonStyle.Primary) {
            Label(if(manual) "打开小布输入法应用信息" else "重启小布输入法",16,Color.White,true)
        }
        val noteStyle=TextStyle(color=muted,fontSize=13.sp,lineHeight=18.sp,
            textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        val tip=when {
            manual -> "请先保存未提交的文字，在应用信息页点击「强行停止」，返回后点击输入测试框重新调出键盘。"
            outcome.isNotEmpty() -> outcome
            !ready -> "连接小布输入法后即可重启。"
            home -> "重启后，下次输入时会重新加载小布输入法。"
            else -> null
        }
        if(tip!=null) BasicText(tip,Modifier.fillMaxWidth().padding(horizontal=8.dp)
            .padding(vertical=8.dp),style=noteStyle)
    }

    @Composable private fun StylePage(index:Int,testHeight:androidx.compose.ui.unit.Dp) {
        val keys=index==2
        val checked=if(keys) keysEnabled else custom
        val active=enabled && checked

        // 优先显示宿主实时回报。尚未收到时使用 1.9.25.17-mkt 实测值，不写入自定义设置。
        val a=nativeAlpha.takeIf { it>=0 } ?: 80
        val r=nativeBlur.takeIf { it>=0 } ?: 150

        Column(Modifier.fillMaxWidth().background(paper,Card).padding(horizontal=16.dp)) {
            Setting(if(keys)"自定义按键样式" else "自定义键盘样式",checked,enabled) {
                if(keys){keysEnabled=it;saveStyle()} else {custom=it;saveStyle()}
            }
        }
        if(keys) Label("本页所有调节需要重新呼出小布输入法生效。",13,muted,
            mod=Modifier.padding(horizontal=14.dp).padding(top=8.dp))
        if(active) {
            Seg(listOf("统一样式","亮色模式","暗色模式"),if(keys)keyMode else mode){
                if(keys){keyMode=it;saveStyle()} else {mode=it;saveStyle()}
            }
            if(keys) KeyBlocks() else Column(Modifier.fillMaxWidth().background(paper,Card).padding(horizontal=16.dp)) {

                Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically) {
                    Label("材质颜色",mod=Modifier.weight(1f))
                    Label(if(rgb<0) "跟随主题" else "#%06X".format(rgb),14,muted)
                }
                Row(Modifier.fillMaxWidth().keepInputFocus().padding(bottom=12.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                    for (c in listOf(-1,0xf0f4ff,0x9ddaff,0xc8b4ff,0xffbdce,0x98e5d0,0x303849,-2)) {
                        val fill=when(c) {
                            -1 -> Brush.horizontalGradient(listOf(Color.White,Color.DarkGray))
                            -2 -> Brush.sweepGradient(listOf(Color.Red,Color.Yellow,Color.Green,Color.Cyan,Color.Blue,Color.Magenta,Color.Red))
                            else -> SolidColor(Color(c or 0xff000000.toInt()))
                        }
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).clickable {
                            if (c == -2) {pickingText=false;picker=true} else {rgb=c;saveStyle()}
                        }.border(if(rgb==c) 2.dp else 0.dp,if(rgb==c) Blue else Color.Transparent,CircleShape)
                            .padding(4.dp).background(fill,CircleShape),contentAlignment=Alignment.Center) {
                            if (c == -2) Label("+",16,Color.White,true)
                        }
                    }
                }
                StyleSlider("不透明度",opacity,a,100,"%"){opacity=it}
                StyleSlider("模糊半径",blurRadius,r,300," px"){blurRadius=it}
            }

        }
        val warning=when {
            !enabled -> "请先在首页启用全局通透材质。"
            active && !status.connected -> "连接小布输入法后同步样式。"
            active && styleReady==false -> "当前输入法未接入样式接口，请确认已重启输入法。"
            else -> null
        }
        if(warning!=null) Label(warning,13,muted,mod=Modifier.padding(horizontal=14.dp,vertical=10.dp))
        RestartButton()
        InputTest(index)
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically) {
            Label("背景测试，点击可更换图片",13,muted,mod=Modifier.weight(1f))
            ResetButton("测试背景",enabled=!loadingImage) { updateImage(reset=true) }
        }
        // 固定画布，选择不同宽高比的图片时不改变背景测试区域。
        val frame=Modifier.fillMaxWidth().height(testHeight).clip(Card)
            .clickable(enabled=!loadingImage,onClickLabel="选择测试图片") {
                selectImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            }
        val image=testImage
        if(image!=null) {
            Image(image,"自选测试背景",frame,contentScale=androidx.compose.ui.layout.ContentScale.FillBounds)
        } else Canvas(frame) {
            val colors=if(dark)
                listOf(Color(0xff573451),Color(0xff965567),Color(0xff47357b),Color(0xff28285c),Color(0xff32649a),Color(0xff342459))
                else listOf(Color(0xffffb7ad),Color(0xffffcead),Color(0xffbf94ea),Color(0xff6375ef),Color(0xff89d9ff),Color(0xffa999ff))
            drawRect(Brush.linearGradient(0f to colors[0],.14f to colors[1],.35f to colors[2],
                .36f to colors[3],.68f to colors[4],1f to colors[5],end=Offset(size.width,size.width*.74f)))
            drawCircle(Color.White.copy(alpha=if(dark) .18f else .48f),size.width*.68f,
                Offset(size.width*.91f,size.width*.36f),style=androidx.compose.ui.graphics.drawscope.Stroke(size.width*.04f))
        }
    }

    // 使用同一窗口内的浮层，避免系统对话框切走输入法焦点。
    @Composable private fun ColorPanel() {
        val base=if(pickingText) keyValues[9].let{if(it<0) ink else Color(it or 0xff000000.toInt())} else if(rgb>=0) Color(rgb or 0xff000000.toInt()) else if(dark) Color(0xff242733) else Color(0xfff0f4ff)
        androidx.activity.compose.BackHandler { picker=false }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.38f))
            .clickable(interactionSource=null,indication=null) { picker=false }
            .safeDrawingPadding().padding(20.dp),contentAlignment=Alignment.Center) {
            var draft by remember { mutableIntStateOf(base.toArgb() and 0xffffff) }
            Column(Modifier.widthIn(max=390.dp).fillMaxWidth().background(paper,Card)
                .clickable(interactionSource=null,indication=null) {}
                .verticalScroll(rememberScrollState(),overscrollEffect=null).padding(20.dp)) {
                Label(if(pickingText)"文字颜色" else "自选材质颜色",19,ink,true)
                Spacer(Modifier.fillMaxWidth().padding(vertical=12.dp).height(46.dp).background(Color(draft or 0xff000000.toInt()),Card))
                for ((shift,title) in listOf(16 to "红",8 to "绿",0 to "蓝")) {
                    val channel=draft shr shift and 255
                    Label("$title   $channel",14,muted)
                    NumericSlider(channel,255) {
                        draft=(draft and (255 shl shift).inv()) or (it shl shift)
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Button(Modifier.weight(1f),onClick={picker=false}) { Label("取消") }
                    Button(Modifier.weight(1f),onClick={if(pickingText)setInk(draft) else {rgb=draft;saveStyle()};picker=false},style=CouiButtonStyle.Primary) { Label("确定",16,Color.White) }
                }
            }
        }
    }

    @Composable private fun Screen() {
        val pager=rememberPagerState { 3 }
        val scope=rememberCoroutineScope()
        val page=pager.currentPage
        val scrolls=listOf(rememberScrollState(),rememberScrollState(),rememberScrollState())
        val backdrop=rememberCouiBackdrop()
        val scroll=scrolls[page]

        val view=androidx.compose.ui.platform.LocalView.current
        val density=androidx.compose.ui.platform.LocalDensity.current
        val testHeight=(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp*.64f).dp.coerceAtLeast(360.dp)
        val imeInsets=WindowInsets.ime
        // 仅键盘上升且输入框即将被遮挡时让出空间，收起不跳回页尾。
        LaunchedEffect(page,density,view) {
            var previous=0
            snapshotFlow { imeInsets.getBottom(density) }.collect { bottom ->
                if(bottom>previous && boxes[page]!=Rect.Zero) {
                    val delta=boxes[page].bottom+bottom+with(density){88.dp.toPx()}-view.height
                    if(delta>0) scroll.scrollBy(delta)
                }
                previous=bottom
            }
        }
        val pageColor=if(dark) Color(0xFF101012) else Color(0xFFF0F1F3)
        val horizontalInsets=WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        val topInset=WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val tabs=remember {
            fun item(title:String,path:String,outline:String=path):CouiNavigationItem {
                fun icon(selected:Boolean)=ImageVector.Builder(title,24.dp,24.dp,24f,24f).apply {
                    addPath(pathData=PathParser().parsePathString(if(selected) path else outline).toNodes(),pathFillType=PathFillType.EvenOdd,
                        fill=if(selected) SolidColor(Color.Black) else null,stroke=SolidColor(Color.Black),
                        strokeLineWidth=if(selected) .55f else 1.65f,strokeLineJoin=StrokeJoin.Round)
                }.build()
                return CouiNavigationItem(title,icon(false),icon(true))
            }
            listOf(item("首页","M3 10 Q3 9 4 8 L10 3 Q12 1.5 14 3 L20 8 Q21 9 21 10 V18 Q21 21 18 21 H6 Q3 21 3 18 Z M9 16 H15 V17 H9 Z"),
                item("键盘样式","M12 2 A10 10 0 1 0 12 22 Q16 22 15 19 Q13 15 17 15 Q22 15 22 11 Q21 2 12 2 Z M6 12 a1.3 1.3 0 1 0 2.6 0 a1.3 1.3 0 1 0 -2.6 0 M9 7.5 a1.3 1.3 0 1 0 2.6 0 a1.3 1.3 0 1 0 -2.6 0 M15 8.5 a1.3 1.3 0 1 0 2.6 0 a1.3 1.3 0 1 0 -2.6 0"),
                // 未选中时使用单线键帽，选中时用镂空字母，避免两条相邻轮廓叠成粗边。
                item("按键样式",
                    "M7 2H17Q22 2 22 7V17Q22 22 17 22H7Q2 22 2 17V7Q2 2 7 2Z M6.5 17.5L10.8 6.5H13.2L17.5 17.5H15L14.15 15H9.85L9 17.5Z M10.55 13H13.45L12 9Z",
                    "M7 3H17Q21 3 21 7V17Q21 21 17 21H7Q3 21 3 17V7Q3 3 7 3Z M8 17L12 7L16 17 M9.4 13.5H14.6"))
        }
        val focus=LocalFocusManager.current
        LaunchedEffect(pager.isScrollInProgress) { if(pager.isScrollInProgress) focus.clearFocus() }
        // 只观察外部轻触，不拦截开关操作或页面滚动。
        Box(Modifier.fillMaxSize().pointerInput(focus,page) {
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                if (keepsFocus(down.position)) return@awaitEachGesture
                var moved=false
                while (true) {
                    val point=awaitPointerEvent(PointerEventPass.Main).changes.singleOrNull() ?: break
                    if ((point.position-down.position).getDistance()>viewConfiguration.touchSlop) moved=true
                    if(!point.pressed) {
                        if(!moved && !keepsFocus(point.position)) focus.clearFocus()
                        break
                    }
                }
            }
        }.background(pageColor),contentAlignment=Alignment.TopCenter) {
            // 分页和滚动覆盖整个窗口，安全区只给页面内容留白。
            HorizontalPager(state=pager,modifier=Modifier.fillMaxSize().couiBackdrop(backdrop),
                overscrollEffect=null) { index ->

                Box(
                    Modifier.fillMaxSize()
                        .background(pageColor)
                        .verticalScroll(scrolls[index],overscrollEffect=null)
                        .windowInsetsPadding(horizontalInsets),
                    contentAlignment=Alignment.TopCenter,
                ) {
                    Column(
                        Modifier.widthIn(max=580.dp).fillMaxWidth()
                            .padding(
                                start=16.dp,end=16.dp,top=topInset,
                                bottom=90.dp+WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                            ),
                    ) {
                        Label(if(index==2)"按键样式" else if(index==1)"键盘样式" else getString(R.string.name),25,ink,true,Modifier.padding(start=8.dp,top=10.dp))
                        if(index!=0) Spacer(Modifier.height(14.dp)) else Label(getString(R.string.description),13,muted,mod=Modifier.padding(start=8.dp,top=5.dp,bottom=15.dp))
                        if (index!=0) StylePage(index,testHeight) else {
                            Panel()
                            InputTest(0)
                            Section("模块设置")
                            Column(Modifier.fillMaxWidth().background(paper,Card).padding(horizontal=16.dp)) {
                                Setting("启用全局通透材质",enabled) {
                                    enabled=it
                                    prefs.edit().putBoolean(Policy.ENABLED,it).apply()
                                    refresh()
                                }
                                Label("为全部应用启用原生通透材质。\n移除输入法夜间模式限制及皮肤限制。",13,muted,mod=Modifier.padding(bottom=14.dp))
                                DividerLine()
                                Setting("智能圆角适配",smart,enabled) {
                                    smart=it
                                    prefs.edit().putBoolean(Policy.SMART,it).apply()
                                    refresh()
                                }
                                Label(when { !enabled -> "开启全局通透材质后可用。"; smart -> "依据场景自适应输入法圆角。"; else -> "第三方应用中的全宽键盘统一使用直角。" },
                                    13,muted,mod=Modifier.padding(bottom=14.dp))
                                if(enabled && smart) {
                                    DividerLine()
                                    LinkRow("自定义圆角",if(radii==StyleRules.DEFAULT_CORNERS.toList())"默认" else "已调整"){cornerSheet.value=true}
                                }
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
                            RestartButton(home=true)
                            About()
                            LogPanel()
                        }
                    }
                }
            }
            // 绘制阶段读取滚动距离，只模糊状态栏背后的内容，渐隐遮罩限制在离屏层内。
            if(topInset>0.dp) Spacer(Modifier.fillMaxWidth().height(topInset+24.dp)
                .drawCouiBackdrop(backdrop,shape={RectangleShape},effects={
                    val t=(scroll.value/44.dp.toPx()).coerceIn(0f,1f)
                    blur(14.dp.toPx()*t*t*(3f-2f*t))
                },onDrawSurface={
                    val t=(scroll.value/44.dp.toPx()).coerceIn(0f,1f)
                    drawRect(pageColor,alpha=.68f*t*t*(3f-2f*t))
                    drawRect(Brush.verticalGradient(listOf(Color.Black,Color.Transparent),
                        startY=topInset.toPx()*.85f,endY=size.height),blendMode=BlendMode.DstIn)
                }))
            if (!WindowInsets.isImeVisible) NavigationBar(modifier=Modifier.align(Alignment.BottomCenter).windowInsetsPadding(horizontalInsets),
                backdrop=backdrop,items=tabs,selectedIndex=page,onSelection={ focus.clearFocus(); scope.launch { if(kotlin.math.abs(it-page)>1) pager.scrollToPage(it) else pager.animateScrollToPage(it) } })
            CornerPanel()

            if(picker) ColorPanel()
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
