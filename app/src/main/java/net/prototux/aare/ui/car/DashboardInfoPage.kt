package net.prototux.aare.ui.car

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.Display
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import android.webkit.JavascriptInterface
import java.util.concurrent.atomic.AtomicBoolean
import net.prototux.aare.car.CarData
import java.util.Locale

private val DashBg = Color(0xFF07111F)
private val DashPanel = Color(0xFF101E2D)
private val DashPanel2 = Color(0xFF1A3042)
private val DashCyan = Color(0xFF42D9E8)
private val DashGreen = Color(0xFF9BE66B)
private val DashMuted = Color(0xFF91A9BA)
private val DashWhite = Color(0xFFEAF5FC)

private data class DeviceSnapshot(
    val totalRam: Long = 0, val freeRam: Long = 0,
    val totalStorage: Long = 0, val freeStorage: Long = 0,
    val battery: Int = -1, val charging: Boolean = false, val batteryTempC: Float? = null,
    val displayId: Int = -1, val width: Int = 0, val height: Int = 0,
    val refreshRate: Float = 0f, val densityDpi: Int = 0,
    val cpuModel: String = "—", val cpuCores: Int = 0, val cpuMaxMhz: Int = 0, val cpuCurrentMhz: Int = 0,
    val gpuModel: String = "ไม่สามารถอ่านชื่อ GPU ได้", val gpuCurrentMhz: Int = 0, val gpuMaxMhz: Int = 0,
    val cpuCoreMaxMhz: List<Int> = emptyList(), val cpuThermalPaths: List<String> = emptyList(),
)

@Composable
internal fun DashboardInfoPage(page: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val car by CarData.state.collectAsState()
    var device by remember(context) { mutableStateOf(DeviceSnapshot()) }
    // Read the full device snapshot only when entering this page. PhonePage handles manual Refresh.
    LaunchedEffect(context, page) {
        if (page != 1) device = withContext(Dispatchers.IO) { readSnapshot(context) }
    }

    val title = when (page) { 1 -> "VEHICLE INTELLIGENCE"; 2 -> "PHONE INTELLIGENCE"; else -> "SYSTEM & DISPLAY" }
    val subtitle = when (page) { 1 -> "ข้อมูลจากเซ็นเซอร์รถที่เชื่อมต่อ"; 2 -> "สถานะฮาร์ดแวร์และทรัพยากรโทรศัพท์"; else -> "สถานะระบบ Mereview และจอแสดงผล" }

    Column(
        modifier.fillMaxSize()
            .background(if (page == 2) Brush.verticalGradient(listOf(Color(0xFF090D16), Color(0xFF090D16))) else Brush.verticalGradient(listOf(Color(0xFF050B14), Color(0xFF0A1928), Color(0xFF07111F))))
            .then(if (page == 2) Modifier else Modifier.verticalScroll(rememberScrollState()))
            .padding(horizontal = if (page == 2) 16.dp else 22.dp, vertical = if (page == 2) 8.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (page != 2) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(50.dp).border(1.dp, DashCyan.copy(alpha = .35f), RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF173D50), Color(0xFF102033))), RoundedCornerShape(16.dp))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(when (page) { 1 -> Icons.Rounded.DirectionsCar; 2 -> Icons.Rounded.PhoneAndroid; else -> Icons.Rounded.Build },
                        null, tint = DashCyan, modifier = Modifier.size(27.dp))
                }
            }
            Column(Modifier.weight(1f).padding(start = 13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("MEREVIEW  /  LIVE MONITOR", color = DashCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text(title, color = DashWhite, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = DashMuted, fontSize = 12.sp)
            }
            LiveTag()
        }
        }
        when (page) {
            1 -> VehiclePage(car)
            2 -> PhonePage(device) { refreshed -> device = refreshed }
            else -> SystemPage(context, device, car.connected, car.identity?.let { listOf(it.make, it.model).filter(String::isNotBlank).joinToString(" ") }.orEmpty())
        }
    }
}

@Composable
private fun VehiclePage(car: CarData.State) {
    val speed = car.speed?.value?.metersPerSecond?.times(3.6f)
    val rpm = car.rpm?.value
    val name = car.identity?.let { listOf(it.make, it.model).filter(String::isNotBlank).joinToString(" ") }
        ?.ifBlank { "ไม่ระบุรุ่น" } ?: "ยังไม่เชื่อมต่อรถ"

    Surface(color = DashPanel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("CONNECTED VEHICLE", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(name, color = DashWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(if (car.connected) "รับข้อมูลจากรถแล้ว" else "รอการเชื่อมต่อข้อมูลรถ",
                    color = if (car.connected) DashGreen else DashMuted, fontSize = 12.sp)
            }
            StatusDot(car.connected)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Surface(color = DashPanel, shape = RoundedCornerShape(22.dp), modifier = Modifier.weight(1.15f)) {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("VEHICLE SPEED", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawArc(DashPanel2, 135f, 270f, false, style = Stroke(11.dp.toPx(), cap = StrokeCap.Round))
                        if (speed != null) drawArc(DashCyan, 135f, speed.coerceIn(0f, 240f) / 240f * 270f, false,
                            style = Stroke(11.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(speed?.let { String.format(Locale.getDefault(), "%.0f", it) } ?: "—",
                            color = DashWhite, fontSize = 31.sp, fontWeight = FontWeight.Bold)
                        Text("km/h", color = DashMuted, fontSize = 11.sp)
                    }
                }
            }
        }
        Surface(color = DashPanel, shape = RoundedCornerShape(22.dp), modifier = Modifier.weight(1f)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("ENGINE RPM", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(rpm?.let { String.format(Locale.getDefault(), "%.0f", it) } ?: "—",
                    color = DashCyan, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                androidx.compose.material3.HorizontalDivider(color = DashMuted.copy(alpha = .2f))
                Text("GEAR", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(car.gearName?.uppercase(Locale.getDefault()) ?: "—",
                    color = DashWhite, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    val fuel = car.fuel?.value?.levelPercent
    MetricGrid(listOf(
        Triple("เชื้อเพลิง", fuel?.let { "$it%" } ?: "ไม่มีข้อมูล", fuel?.coerceIn(0, 100)?.div(100f)),
        Triple("เลขไมล์", car.odometer?.let { String.format(Locale.getDefault(), "%.1f km", it.value.km) } ?: "ไม่มีข้อมูล", null),
        Triple("อุณหภูมิภายนอก", car.environment?.value?.temperatureC?.let { String.format(Locale.getDefault(), "%.1f °C", it) } ?: "ไม่มีข้อมูล", null),
        Triple("แรงดันลมยาง", car.tirePressuresKpa?.value?.takeIf { it.isNotEmpty() }?.joinToString(" / ") { String.format(Locale.getDefault(), "%.0f", it) }?.plus(" kPa") ?: "ไม่มีข้อมูล", null),
        Triple("เบรกมือ", car.parkingBrake?.value?.let { if (it) "ทำงาน" else "ปลดแล้ว" } ?: "ไม่มีข้อมูล", null),
        Triple("ประตูรถ", car.doors?.value?.let { if (it.anyOpen) "มีประตูเปิด" else "ปิดทั้งหมด" } ?: "ไม่มีข้อมูล", null),
    ))
    SectionHeading("VEHICLE ALERTS", "สถานะไฟและการแจ้งเตือน")
    val lights = car.lights?.value
    val alerts = listOf(
        Triple("ไฟหน้า", when (lights?.headLights) { CarData.HeadLights.ON -> "เปิด"; CarData.HeadLights.HIGH -> "ไฟสูง"; CarData.HeadLights.OFF -> "ปิด"; null -> "ไม่มีข้อมูล" }, lights?.headLights != null && lights.headLights != CarData.HeadLights.OFF),
        Triple("ไฟเลี้ยว", when (lights?.turn) { CarData.Turn.LEFT -> "เลี้ยวซ้าย"; CarData.Turn.RIGHT -> "เลี้ยวขวา"; CarData.Turn.NONE -> "ปิด"; null -> "ไม่มีข้อมูล" }, lights?.turn != null && lights.turn != CarData.Turn.NONE),
        Triple("ไฟฉุกเฉิน", lights?.hazard?.let { if (it) "เปิด" else "ปิด" } ?: "ไม่มีข้อมูล", lights?.hazard == true),
        Triple("เตือนน้ำมัน", car.fuel?.value?.low?.let { if (it) "น้ำมันใกล้หมด" else "ปกติ" } ?: "ไม่มีข้อมูล", car.fuel?.value?.low == true),
        Triple("เบรกมือ", car.parkingBrake?.value?.let { if (it) "ดึงอยู่" else "ปลดแล้ว" } ?: "ไม่มีข้อมูล", car.parkingBrake?.value == true),
        Triple("ประตู / ฝากระโปรง", car.doors?.value?.let { if (it.anyOpen) "มีจุดเปิดอยู่" else "ปิดทั้งหมด" } ?: "ไม่มีข้อมูล", car.doors?.value?.anyOpen == true),
    )
    alerts.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { (label, value, active) ->
                Surface(color = if (active) Color(0xFF3A2028) else DashPanel, shape = RoundedCornerShape(15.dp), modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(label, color = DashMuted, fontSize = 11.sp)
                        Text(value, color = if (active) Color(0xFFFF8C9A) else DashWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    SectionHeading("TRIP & ENERGY", "ระยะทางและพลังงาน")
    MetricGrid(listOf(
        Triple("ระยะทางที่วิ่งได้", car.fuel?.value?.rangeKm?.let { "${it} km" } ?: "ไม่มีข้อมูลจากรถ", null),
        Triple("ระยะทาง Trip", car.odometer?.value?.tripKm?.let { String.format(Locale.getDefault(), "%.1f km", it) } ?: "ไม่มีข้อมูล", null),
        Triple("แรงดันแบตเตอรี่รถ", "ไม่มีเซนเซอร์แรงดันจาก Head Unit", null),
        Triple("อัตราสิ้นเปลือง", "ไม่มีเซนเซอร์อัตราสิ้นเปลืองจาก Head Unit", null),
        Triple("รหัสแจ้งเตือน DTC", car.diagnostics?.value?.let { if (it.isEmpty()) "ไม่พบรหัส" else "มีข้อมูล DTC ${it.size} ไบต์" } ?: "ไม่มีข้อมูล", null),
    ))
    val latest = listOfNotNull(car.speed?.atMillis, car.rpm?.atMillis, car.gear?.atMillis, car.fuel?.atMillis).maxOrNull()
    Text(latest?.let { "ข้อมูลเซ็นเซอร์ล่าสุด: ${((System.currentTimeMillis() - it).coerceAtLeast(0) / 1000)} วินาทีที่แล้ว" }
        ?: "ยังไม่มีข้อมูลเซ็นเซอร์จากรถ", color = DashMuted, fontSize = 11.sp)
}

@Composable
private fun PhonePage(s: DeviceSnapshot, onSnapshotRefresh: (DeviceSnapshot) -> Unit) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }
    val latestSnapshot by rememberUpdatedState(s)
    val latestRefreshCallback by rememberUpdatedState(onSnapshotRefresh)
    val refreshRequested = remember { AtomicBoolean(false) }
    val liveMonitoring = remember { AtomicBoolean(true) }
    val accessMode = remember { detectAccessMode() }

    Box(Modifier.fillMaxWidth().height(980.dp)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                android.webkit.WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowContentAccess = false
                    settings.allowFileAccessFromFileURLs = false
                    settings.allowUniversalAccessFromFileURLs = false
                    addJavascriptInterface(object {
                        @JavascriptInterface fun requestRefresh() { refreshRequested.set(true) }
                        @JavascriptInterface fun setLiveEnabled(enabled: Boolean) { liveMonitoring.set(enabled) }
                    }, "DashboardNative")
                    isVerticalScrollBarEnabled = true
                    isHorizontalScrollBarEnabled = false
                    // Let vertical drags stay with WebView scrolling while preserving horizontal page swipes.
                    var downX = 0f
                    var downY = 0f
                    var verticalDrag = false
                    val touchSlop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
                    setOnTouchListener { view, event ->
                        when (event.actionMasked) {
                            android.view.MotionEvent.ACTION_DOWN -> {
                                downX = event.x
                                downY = event.y
                                verticalDrag = false
                            }
                            android.view.MotionEvent.ACTION_MOVE -> {
                                val dx = kotlin.math.abs(event.x - downX)
                                val dy = kotlin.math.abs(event.y - downY)
                                if (!verticalDrag && dy > touchSlop && dy > dx) {
                                    verticalDrag = true
                                    view.parent?.requestDisallowInterceptTouchEvent(true)
                                } else if (!verticalDrag && dx > touchSlop && dx > dy) {
                                    view.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                            }
                            android.view.MotionEvent.ACTION_UP,
                            android.view.MotionEvent.ACTION_CANCEL -> {
                                verticalDrag = false
                                view.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                        }
                        false
                    }
                    webViewClient = object : android.webkit.WebViewClient() {
                        override fun onPageFinished(view: android.webkit.WebView, url: String?) {
                            super.onPageFinished(view, url)
                            pageLoaded = true
                        }
                    }
                    webView = this
                    loadUrl("file:///android_asset/index.html")
                }
            },
            update = { view -> if (webView !== view) webView = view }
        )

        Column(
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                color = Color(0xDD142B3B),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.border(1.dp, DashCyan.copy(alpha = .55f), RoundedCornerShape(24.dp)),
            ) {
                IconButton(onClick = {
                    webView?.evaluateJavascript("((document.scrollingElement || document.documentElement).scrollBy({ top: -Math.max(1, window.innerHeight * 0.75), behavior: \'smooth\' }))", null)
                }) {
                    Icon(Icons.Rounded.ArrowUpward, "เลื่อนขึ้น", tint = DashCyan)
                }
            }
            Surface(
                color = Color(0xDD142B3B),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.border(1.dp, DashCyan.copy(alpha = .55f), RoundedCornerShape(24.dp)),
            ) {
                IconButton(onClick = {
                    webView?.evaluateJavascript("((document.scrollingElement || document.documentElement).scrollBy({ top: Math.max(1, window.innerHeight * 0.75), behavior: \'smooth\' }))", null)
                }) {
                    Icon(Icons.Rounded.ArrowDownward, "เลื่อนลง", tint = DashCyan)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pageLoaded = false
            webView?.apply { stopLoading(); loadUrl("about:blank"); destroy() }
            webView = null
        }
    }

    LaunchedEffect(webView, pageLoaded, s) {
        val view = webView ?: return@LaunchedEffect
        if (!pageLoaded) return@LaunchedEffect
        val payload = withContext(Dispatchers.IO) { buildDashboardStaticPayload(context, s, accessMode) }
        view.evaluateJavascript("window.updateStaticFromNative && window.updateStaticFromNative($payload);", null)
    }

    LaunchedEffect(webView, pageLoaded) {
        if (webView == null || !pageLoaded) return@LaunchedEffect
        var previousCpuStat = withContext(Dispatchers.IO) { readPhoneCpuStat() }
        while (true) {
            if (refreshRequested.getAndSet(false)) {
                val refreshed = withContext(Dispatchers.IO) { readSnapshot(context) }
                latestRefreshCallback(refreshed)
            }
            if (liveMonitoring.get()) {
                val snapshot = latestSnapshot
                val live = withContext(Dispatchers.IO) {
                    val memory = ActivityManager.MemoryInfo()
                    (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(memory)
                    val cores = readPhoneCoreFrequencies(snapshot.cpuCores, snapshot.cpuCoreMaxMhz)
                    val currentCpuStat = readPhoneCpuStat()
                    val cpuLoad = if (previousCpuStat != null && currentCpuStat != null) {
                        val totalDelta = currentCpuStat.first - previousCpuStat.first
                        val idleDelta = currentCpuStat.second - previousCpuStat.second
                        if (totalDelta > 0L) ((totalDelta - idleDelta).toFloat() / totalDelta * 100f).coerceIn(0f, 100f) else null
                    } else null
                    previousCpuStat = currentCpuStat
                    val cpuTemp = readCpuTemperatureC(snapshot.cpuThermalPaths)
                    val batteryTemp = readBatteryTemperatureC(context)
                    org.json.JSONObject().apply {
                        put("cpuLoadPct", cpuLoad ?: org.json.JSONObject.NULL)
                        put("ramTotalBytes", memory.totalMem)
                        put("ramFreeBytes", memory.availMem)
                        put("cpuTempC", cpuTemp ?: org.json.JSONObject.NULL)
                        put("batteryTempC", batteryTemp ?: org.json.JSONObject.NULL)
                        put("cores", org.json.JSONArray().apply {
                            cores.forEach { c -> put(org.json.JSONObject().put("index", c.first).put("currentMhz", c.second).put("maxMhz", c.third)) }
                        })
                    }.toString()
                }
                webView?.evaluateJavascript("window.updateLiveFromNative && window.updateLiveFromNative($live);", null)
            }
            delay(2_000)
        }
    }
}

@Composable
private fun PhoneProgress(value: Float, color: Color, height: androidx.compose.ui.unit.Dp = 6.dp) {
    LinearProgressIndicator(
        progress = { value.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)),
        color = color,
        trackColor = color.copy(alpha = .15f)
    )
}

@Composable
private fun PhoneStatusBadge(label: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = .15f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PhoneControlPill(label: String, bg: Color, textColor: Color, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(bg).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(label, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PhoneCoreBox(index: Int, current: Int, max: Int, bg: Color, primary: Color, secondary: Color, accent: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("CPU " + index, color = secondary, fontSize = 10.sp)
        Text(if (current > 0) current.toString() + " MHz" else "N/A", color = if (current > 0) primary else secondary,
            fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        PhoneProgress(if (max > 0) current.toFloat() / max else 0f, accent, 3.dp)
    }
}

@Composable
private fun PhoneCpuSparkline(points: List<Float>, lineColor: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val step = size.width / (points.size - 1)
        val stroke = androidx.compose.ui.graphics.Path()
        val fill = androidx.compose.ui.graphics.Path()
        points.forEachIndexed { index, value ->
            val x = index * step
            val y = size.height - value.coerceIn(0f, 100f) / 100f * size.height
            if (index == 0) { stroke.moveTo(x, y); fill.moveTo(x, size.height); fill.lineTo(x, y) }
            else { stroke.lineTo(x, y); fill.lineTo(x, y) }
        }
        fill.lineTo(size.width, size.height)
        fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = .28f), Color.Transparent)))
        drawPath(stroke, lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        val lastY = size.height - points.last().coerceIn(0f, 100f) / 100f * size.height
        drawCircle(lineColor, 4.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width, lastY))
    }
}

@Composable
private fun PhoneSpecRow(label: String, value: String, primary: Color, secondary: Color, border: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = secondary, fontSize = 12.sp)
        Text(text = value.ifBlank { "N/A" }, color = primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}


private fun readPhoneCpuStat(): Pair<Long, Long>? = runCatching {
    val line = java.io.File("/proc/stat").useLines { rows -> rows.firstOrNull { it.startsWith("cpu ") } }
        ?: return null
    val values = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
    if (values.size < 4) return null
    values.sum() to (values[3] + (values.getOrNull(4) ?: 0L))
}.getOrNull()

private fun readPhoneCoreFrequencies(count: Int, maxFrequencies: List<Int>): List<Triple<Int, Int, Int>> =
    (0 until count.coerceIn(0, 8)).map { index ->
        val current = runCatching {
            java.io.File("/sys/devices/system/cpu/cpu" + index + "/cpufreq/scaling_cur_freq").readText().trim().toLong() / 1000L
        }.getOrDefault(0L).toInt()
        Triple(index, current, maxFrequencies.getOrElse(index) { 0 })
    }

private fun readCpuTemperatureC(paths: List<String>): Float? = paths.mapNotNull { path ->
    runCatching {
        val raw = java.io.File(path).readText().trim().toFloat()
        val celsius = if (kotlin.math.abs(raw) >= 1000f) raw / 1000f else raw
        celsius.takeIf { it in 0f..150f }
    }.getOrNull()
}.maxOrNull()

private fun readBatteryTemperatureC(context: Context): Float? = runCatching {
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val raw = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
    if (raw >= 0) raw / 10f else null
}.getOrNull()

private fun findCpuThermalPaths(): List<String> = runCatching {
    val paths = linkedSetOf<String>()
    val roots = listOf("/sys/class/thermal", "/sys/devices/virtual/thermal")
    roots.flatMap { root -> java.io.File(root).listFiles().orEmpty().toList() }
        .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
        .forEach { zone ->
            val type = runCatching {
                java.io.File(zone, "type").readText().trim().lowercase(Locale.ROOT)
            }.getOrDefault("")
            val excluded = listOf("battery", "skin", "usb", "charger", "pa", "gpu", "modem", "wifi", "camera", "display")
                .any { type.contains(it) }
            // Qualcomm/Samsung kernels commonly expose names such as cpu-0-0-user or tsens_tz_sensorN.
            val cpuSensor = listOf("cpu", "cpuss", "soc", "ap", "cluster", "little", "big", "tsens")
                .any { token -> type.contains(token) }
            val temp = java.io.File(zone, "temp")
            if (type.isNotBlank() && cpuSensor && !excluded && temp.exists()) paths.add(temp.absolutePath)
        }

    // Some kernels expose CPU temperature through cpufreq or hwmon instead of thermal_zoneN.
    listOf(
        "/sys/devices/system/cpu/cpu0/cpufreq/cpu_temp",
        "/sys/devices/system/cpu/cpu0/cpufreq/FakeShmoo_cpu_temp",
    ).forEach { if (java.io.File(it).exists()) paths.add(it) }

    java.io.File("/sys/class/hwmon").listFiles().orEmpty().forEach { hwmon ->
        val name = sequenceOf(java.io.File(hwmon, "name"), java.io.File(hwmon, "device/name"))
            .mapNotNull { file -> runCatching { file.readText().trim().lowercase(Locale.ROOT) }.getOrNull() }
            .firstOrNull().orEmpty()
        val excluded = listOf("battery", "gpu", "wifi", "modem", "charger").any { name.contains(it) }
        val cpuSensor = listOf("cpu", "cpuss", "soc", "ap", "tsens").any { name.contains(it) }
        if (cpuSensor && !excluded) {
            hwmon.listFiles().orEmpty()
                .filter { it.name.matches(Regex("temp[0-9]+_input")) && it.exists() }
                .forEach { paths.add(it.absolutePath) }
        }
    }
    paths.toList()
}.getOrDefault(emptyList())

private fun readPhoneCoreMaxFrequencies(count: Int): List<Int> =
    (0 until count.coerceIn(0, 8)).map { index ->
        runCatching {
            java.io.File("/sys/devices/system/cpu/cpu" + index + "/cpufreq/cpuinfo_max_freq").readText().trim().toLong() / 1000L
        }.getOrDefault(0L).toInt()
    }

@Composable
private fun DeviceBadge(label: String, background: Color, foreground: Color) {
    Surface(color = background, shape = RoundedCornerShape(6.dp)) {
        Text(label, color = foreground, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TelemetryPanel(title: String, headline: String, modifier: Modifier, accent: Color,
    content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Color(0xFF1A1A1C), shape = RoundedCornerShape(14.dp),
        modifier = modifier.heightIn(min = 245.dp).border(1.dp, Color(0xFF303238), RoundedCornerShape(14.dp))) {
        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Color(0xFFE5E6E9), fontSize = 11.sp, fontWeight = FontWeight.Bold, minLines = 2, maxLines = 2)
            Text(headline, color = accent, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun DeviceProgress(value: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF303034))) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight()
            .clip(RoundedCornerShape(20.dp)).background(color))
    }
}

@Composable
private fun DeviceMiniValue(label: String, value: String) {
    Surface(color = Color(0xFF111113), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = Color(0xFF858991), fontSize = 9.sp)
            Text(value, color = Color(0xFFE7E8EA), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DeviceSpecRow(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = Color(0xFF1C1C1F), shape = RoundedCornerShape(9.dp),
        modifier = modifier.border(1.dp, Color(0xFF303238), RoundedCornerShape(9.dp))) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color(0xFF9DA1A9), fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(value.ifBlank { "N/A" }, color = Color(0xFFE8E9EB), fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun readNetworkTransport(context: Context): String {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return "N/A"
    val network = cm.activeNetwork ?: return "Offline"
    val caps = cm.getNetworkCapabilities(network) ?: return "N/A"
    return when {
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
        else -> "Other"
    }
}

private fun readVpnState(context: Context): String {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return "N/A"
    val network = cm.activeNetwork ?: return "N/A"
    val caps = cm.getNetworkCapabilities(network) ?: return "N/A"
    return if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) "Connected" else "Not connected"
}

@Composable
private fun SystemPage(context: Context, s: DeviceSnapshot, carConnected: Boolean, headUnitName: String) {
    val version = remember(context) {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            @Suppress("DEPRECATION") val old = info.versionCode
            (if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else old.toLong()).toString()
        }.getOrDefault("—")
    }
    val accessMode = remember { detectAccessMode() }
    val accessColor = when (accessMode) {
        "ROOT" -> DashGreen
        "SHIZUKU" -> DashCyan
        else -> DashMuted
    }
    val displayAvailable = s.displayId >= 0 && s.width > 0 && s.height > 0

    // Match the Vehicle/Phone cockpit language: a prominent status card, clear sections,
    // and the same telemetry metric cards used by the other dashboard pages.
    Surface(
        color = DashPanel,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                color = DashPanel2,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.size(54.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Build, null, tint = DashCyan, modifier = Modifier.size(28.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("MEREVIEW PLATFORM", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("SYSTEM STATUS", color = DashWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("เวอร์ชัน $version · Android ${Build.VERSION.RELEASE}", color = DashMuted, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                StatusDot(carConnected)
                Text(if (carConnected) "ONLINE" else "OFFLINE",
                    color = if (carConnected) DashGreen else DashMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    SectionHeading("ACCESS & CONNECTION", "สิทธิ์และสถานะการเชื่อมต่อ")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = DashPanel,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("ACCESS MODE", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(accessMode, color = accessColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    when (accessMode) {
                        "ROOT" -> "ได้รับสิทธิ์ Root"
                        "SHIZUKU" -> "เชื่อมต่อ Shizuku แล้ว"
                        else -> "ทำงานด้วยสิทธิ์มาตรฐาน"
                    },
                    color = DashMuted, fontSize = 11.sp,
                )
            }
        }
        Surface(
            color = DashPanel,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("CAR CONNECTION", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(if (carConnected) "CONNECTED" else "DISCONNECTED",
                    color = if (carConnected) DashGreen else DashMuted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(headUnitName.ifBlank { "ยังไม่ทราบชื่อจอรถ" },
                    color = DashWhite, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    SectionHeading("DEVICE & PLATFORM", "ข้อมูลระบบและอุปกรณ์")
    MetricGrid(listOf(
        Triple("Mereview Version", version, null),
        Triple("Android Build", Build.DISPLAY.ifBlank { Build.VERSION.RELEASE }, null),
        Triple("Device", Build.DEVICE, null),
        Triple("Product", Build.PRODUCT, null),
        Triple("Android API", Build.VERSION.SDK_INT.toString(), null),
        Triple("Access Mode", accessMode, null),
    ))

    SectionHeading("CAR DISPLAY / HEAD UNIT", "ข้อมูลหน้าจอแสดงผล")
    Surface(
        color = DashPanel,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Tv, null, tint = DashCyan, modifier = Modifier.size(23.dp))
                Spacer(Modifier.width(9.dp))
                Text("DISPLAY TELEMETRY", color = DashWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Surface(
                    color = if (displayAvailable) Color(0xFF12372F) else DashPanel2,
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text(
                        if (displayAvailable) "AVAILABLE" else "NOT AVAILABLE",
                        color = if (displayAvailable) DashGreen else DashMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("RESOLUTION", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (displayAvailable) "${s.width} × ${s.height}" else "—",
                        color = DashWhite, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    )
                    Text("พิกเซล", color = DashMuted, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("REFRESH RATE", color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (s.refreshRate > 0f) String.format(Locale.getDefault(), "%.1f Hz", s.refreshRate) else "—",
                        color = DashCyan, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            androidx.compose.material3.HorizontalDivider(color = DashMuted.copy(alpha = .2f))
            MetricGrid(listOf(
                Triple("Display ID", if (s.displayId >= 0) s.displayId.toString() else "—", null),
                Triple("Density", if (s.densityDpi > 0) "${s.densityDpi} DPI" else "—", null),
                Triple("Pixel Size", if (displayAvailable) "${s.width} × ${s.height} px" else "—", null),
                Triple("Display Status", if (displayAvailable) "AVAILABLE" else "NOT AVAILABLE", null),
            ))
            Text(
                "หมายเหตุ: ค่านี้อ่านจาก Display ที่ Context ปัจจุบันผูกอยู่ หากจอรถเป็น Virtual Display แยก ต้องอ่านจาก Virtual Display โดยตรงจึงจะแสดงสเปกของจอนั้นได้",
                color = DashMuted, fontSize = 10.sp,
            )
        }
    }
}
@Composable
private fun UsagePanel(title: String, used: Long, total: Long, modifier: Modifier) {
    val fraction = if (total > 0) used.toFloat() / total.toFloat() else 0f
    Surface(color = Color(0xFF0D1B2A), shape = RoundedCornerShape(19.dp),
        modifier = modifier.border(1.dp, DashCyan.copy(alpha = .16f), RoundedCornerShape(19.dp))) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = DashMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(formatBytes(used), color = DashWhite, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text("จาก ${formatBytes(total)}", color = DashMuted, fontSize = 11.sp)
            LinearProgressIndicator(fraction.coerceIn(0f, 1f), Modifier.fillMaxWidth().height(6.dp),
                color = DashCyan, trackColor = DashPanel2)
        }
    }
}

@Composable
private fun MetricGrid(items: List<Triple<String, String, Float?>>) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        items.chunked(2).forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEachIndexed { index, (label, value, progress) ->
                    val shape = RoundedCornerShape(topStart = 5.dp, topEnd = 17.dp, bottomEnd = 17.dp, bottomStart = 17.dp)
                    Surface(
                        color = Color(0xFF0D1B2A), shape = shape,
                        modifier = Modifier.weight(1f).border(
                            1.dp, DashCyan.copy(alpha = if ((rowIndex + index) % 3 == 0) .24f else .11f), shape
                        )
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 76.dp)) {
                            Box(Modifier.width(3.dp).fillMaxHeight().background(
                                Brush.verticalGradient(listOf(DashCyan.copy(alpha = .9f), DashCyan.copy(alpha = .12f)))
                            ))
                            Column(
                                Modifier.weight(1f).padding(horizontal = 13.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(DashCyan.copy(alpha = .8f)))
                                    Text(label.uppercase(Locale.getDefault()), color = DashMuted, fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        letterSpacing = .7.sp)
                                }
                                Text(value, color = DashWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (progress != null) LinearProgressIndicator(progress.coerceIn(0f, 1f),
                                    Modifier.fillMaxWidth().height(3.dp), color = DashGreen, trackColor = DashPanel2)
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(20.dp).height(2.dp).background(DashCyan))
            Text(title, color = DashCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        }
        Text(subtitle, color = DashWhite, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LiveTag() {
    Surface(color = Color(0xFF12372F), shape = RoundedCornerShape(30.dp)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(DashGreen))
            Text("LIVE", color = DashGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatusDot(active: Boolean) {
    Box(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(if (active) DashGreen else DashMuted))
}


private fun buildDashboardStaticPayload(context: Context, snapshot: DeviceSnapshot, accessMode: String): String {
    val seconds = android.os.SystemClock.elapsedRealtime() / 1000L
    val uptime = "%02d:%02d:%02d".format(Locale.getDefault(), seconds / 3600, (seconds / 60) % 60, seconds % 60)
    val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.ifBlank { Build.HARDWARE } else Build.HARDWARE
    return org.json.JSONObject().apply {
        put("deviceName", (Build.MANUFACTURER + " " + Build.MODEL).trim())
        put("androidVersion", Build.VERSION.RELEASE ?: "N/A")
        put("apiLevel", Build.VERSION.SDK_INT)
        put("accessMode", accessMode)
        put("kernel", System.getProperty("os.version").orEmpty().ifBlank { "N/A" })
        put("buildId", Build.DISPLAY.ifBlank { "N/A" })
        put("securityPatch", if (Build.VERSION.SDK_INT >= 23) Build.VERSION.SECURITY_PATCH.ifBlank { "N/A" } else "N/A")
        put("bootloader", Build.BOOTLOADER.ifBlank { "N/A" })
        put("uptime", uptime)
        put("socModel", soc)
        put("cpuModel", snapshot.cpuModel)
        put("cpuCores", snapshot.cpuCores)
        put("cpuCurrentMhz", snapshot.cpuCurrentMhz)
        put("cpuMaxMhz", snapshot.cpuMaxMhz)
        put("ramTotalBytes", snapshot.totalRam)
        put("ramFreeBytes", snapshot.freeRam)
        put("batteryLevel", snapshot.battery)
        put("charging", snapshot.charging)
        put("batteryTempC", snapshot.batteryTempC ?: org.json.JSONObject.NULL)
        put("storageTotalBytes", snapshot.totalStorage)
        put("storageFreeBytes", snapshot.freeStorage)
        put("gpuModel", snapshot.gpuModel)
        put("gpuCurrentMhz", snapshot.gpuCurrentMhz)
        put("gpuMaxMhz", snapshot.gpuMaxMhz)
        put("displayResolution", if (snapshot.width > 0) snapshot.width.toString() + " × " + snapshot.height + " px" else "N/A")
        put("refreshRate", if (snapshot.refreshRate > 0f) "%.1f Hz".format(Locale.getDefault(), snapshot.refreshRate) else "N/A")
        put("densityDpi", snapshot.densityDpi)
        put("displayId", snapshot.displayId)
        put("abi", Build.SUPPORTED_ABIS.firstOrNull() ?: "N/A")
        put("vpnState", readVpnState(context))
    }.toString()
}

private fun readSnapshot(context: Context): DeviceSnapshot {
    val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memory = ActivityManager.MemoryInfo()
    activity?.getMemoryInfo(memory)
    val storage = runCatching { StatFs(Environment.getDataDirectory().absolutePath) }.getOrNull()
    val battery = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = (battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
    val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
    val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    val display = (if (Build.VERSION.SDK_INT >= 30) context.display else null) ?: dm?.getDisplay(Display.DEFAULT_DISPLAY)
    val metrics = android.util.DisplayMetrics()
    if (display != null) runCatching { display.getRealMetrics(metrics) }
    val mode = display?.mode
    val cpu = readCpu()
    val gpu = readGpu()
    val coreCount = Runtime.getRuntime().availableProcessors()
    return DeviceSnapshot(
        totalRam = memory.totalMem, freeRam = memory.availMem,
        cpuModel = cpu.first, cpuCores = coreCount, cpuMaxMhz = cpu.second,
        cpuCurrentMhz = cpu.third, gpuModel = gpu.first, gpuCurrentMhz = gpu.second, gpuMaxMhz = gpu.third,
        cpuCoreMaxMhz = readPhoneCoreMaxFrequencies(coreCount), cpuThermalPaths = findCpuThermalPaths(),
        totalStorage = storage?.totalBytes ?: 0L, freeStorage = storage?.availableBytes ?: 0L,
        battery = if (level >= 0) (level * 100 / scale).coerceIn(0, 100) else -1,
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
        batteryTempC = if (temp >= 0) temp / 10f else null,
        displayId = display?.displayId ?: -1,
        width = mode?.physicalWidth ?: metrics.widthPixels,
        height = mode?.physicalHeight ?: metrics.heightPixels,
        refreshRate = display?.refreshRate ?: 0f, densityDpi = metrics.densityDpi,
    )
}

private fun readCpu(): Triple<String, Int, Int> {
    val text = runCatching { java.io.File("/proc/cpuinfo").readText() }.getOrDefault("")
    val model = Regex("(?im)^Hardware\\s*:\\s*(.+)$").find(text)?.groupValues?.get(1)?.trim()
        ?: Regex("(?im)^model name\\s*:\\s*(.+)$").find(text)?.groupValues?.get(1)?.trim()
        ?: Build.HARDWARE
    fun mhz(path: String) = runCatching { java.io.File(path).readText().trim().toLong() / 1000L }.getOrDefault(0L).toInt()
    val cores = Runtime.getRuntime().availableProcessors()
    val max = (0 until cores).map { mhz("/sys/devices/system/cpu/cpu${it}/cpufreq/cpuinfo_max_freq") }.maxOrNull() ?: 0
    val current = (0 until cores).map { mhz("/sys/devices/system/cpu/cpu${it}/cpufreq/scaling_cur_freq") }.filter { it > 0 }.maxOrNull() ?: 0
    return Triple(model, max, current)
}

private fun readGpu(): Triple<String, Int, Int> {
    val model = listOf("/sys/class/kgsl/kgsl-3d0/gpu_model", "/sys/class/kgsl/kgsl-3d0/device/gpu_model")
        .firstNotNullOfOrNull { p -> runCatching { java.io.File(p).readText().trim() }.getOrNull()?.takeIf { it.isNotBlank() } }
        ?: "ไม่สามารถอ่านชื่อ GPU ได้"
    fun mhz(path: String) = runCatching { java.io.File(path).readText().trim().toLong() / 1_000_000L }.getOrDefault(0L).toInt()
    val current = listOf("/sys/class/kgsl/kgsl-3d0/gpuclk", "/sys/class/devfreq/gpu/cur_freq").map(::mhz).firstOrNull { it > 0 } ?: 0
    val max = listOf("/sys/class/kgsl/kgsl-3d0/max_gpuclk", "/sys/class/devfreq/gpu/max_freq").map(::mhz).firstOrNull { it > 0 } ?: 0
    return Triple(model, current, max)
}

private fun detectAccessMode(): String {
    val root = runCatching {
        val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        val output = p.inputStream.bufferedReader().use { it.readText() }
        p.waitFor() == 0 && output.contains("uid=0")
    }.getOrDefault(false)
    if (root) return "ROOT"
    val shizuku = runCatching { rikka.shizuku.Shizuku.pingBinder() && rikka.shizuku.Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
    return if (shizuku) "SHIZUKU" else "STANDARD"
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 1.0) String.format(Locale.getDefault(), "%.1f GB", gb)
    else String.format(Locale.getDefault(), "%.0f MB", bytes / 1_048_576.0)
}
