package net.prototux.aare.ui.car

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.prototux.aare.car.CarData
import net.prototux.aare.car.DtcCodes
import java.util.Locale

@Composable
internal fun VehicleDataScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val data by CarData.state.collectAsState()
    var catalogue by remember { mutableStateOf<Map<String, String>?>(DtcCodes.Catalogue.loaded) }
    LaunchedEffect(Unit) { catalogue = DtcCodes.Catalogue.load(context) }
    val dtcs = remember(data.diagnostics?.atMillis, catalogue) {
        data.diagnostics?.value?.let { DtcCodes.describeAll(it, catalogue) }.orEmpty()
    }
    val speed = data.speed?.value?.metersPerSecond?.times(3.6f)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column {
                Text("ข้อมูลรถยนต์", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(if (data.connected) "เชื่อมต่อกับรถแล้ว · ข้อมูลจากเซนเซอร์" else "รอการเชื่อมต่อกับรถ",
                    color = if (data.connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                data.identity?.let { Text(listOfNotNull(it.make, it.model, it.year?.toString()).filter(String::isNotBlank).joinToString(" "), style = MaterialTheme.typography.titleMedium) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("ความเร็ว", speed?.let { "%.0f".format(Locale.getDefault(), it) } ?: "—", "กม./ชม.", Modifier.weight(1f))
                Metric("รอบเครื่อง", data.rpm?.value?.let { "%.0f".format(Locale.getDefault(), it) } ?: "—", "RPM", Modifier.weight(1f))
                Metric("เกียร์", data.gearName?.uppercase(Locale.getDefault()) ?: "—", "", Modifier.weight(1f))
            }
        }
        item { Section("การขับขี่") {
            RowValue("เลขไมล์", data.odometer?.value?.km?.let { "%.1f กม.".format(Locale.getDefault(), it) })
            RowValue("ระยะทางทริป", data.odometer?.value?.tripKm?.let { "%.1f กม.".format(Locale.getDefault(), it) })
            RowValue("ระดับน้ำมัน", data.fuel?.value?.levelPercent?.let { "$it%" })
            RowValue("ระยะทางคงเหลือ", data.fuel?.value?.rangeKm?.let { "$it กม." })
            RowValue("เตือนน้ำมันต่ำ", data.fuel?.value?.low?.let { if (it) "เตือน" else "ปกติ" })
            RowValue("เบรกมือ", data.parkingBrake?.value?.let { if (it) "ทำงานอยู่" else "ปลดแล้ว" })
            RowValue("ระบบควบคุมความเร็ว", data.speed?.value?.cruiseEngaged?.let { if (it) "เปิด" else "ปิด" })
            RowValue("ความเร็ว Cruise ที่ตั้งไว้", data.speed?.value?.cruiseSetSpeed?.toString())
            RowValue("สถานะการขับขี่ (AAP)", data.drivingStatus?.value?.toString())
        } }
        item { Section("สภาพรถและอุณหภูมิ") {
            RowValue("อุณหภูมิภายนอก", data.environment?.value?.temperatureC?.let { "%.1f °C".format(Locale.getDefault(), it) })
            RowValue("แรงดันอากาศ", data.environment?.value?.pressureKpa?.let { "%.1f kPa".format(Locale.getDefault(), it) })
            RowValue("ระดับฝน (ค่าจากรถ)", data.environment?.value?.rain?.toString())
            RowValue("อุณหภูมิแอร์ปัจจุบัน", data.hvac?.value?.currentC?.let { "%.1f °C".format(Locale.getDefault(), it) })
            RowValue("อุณหภูมิแอร์ที่ตั้งไว้", data.hvac?.value?.targetC?.let { "%.1f °C".format(Locale.getDefault(), it) })
            RowValue("โหมดกลางคืน", data.nightMode?.value?.let { if (it) "กลางคืน" else "กลางวัน" })
            RowValue("เข็มทิศ", data.compass?.value?.bearingDeg?.let { "%.0f°".format(Locale.getDefault(), it) })
            RowValue("มุมก้ม/เงย", data.compass?.value?.pitchDeg?.let { "%.1f°".format(Locale.getDefault(), it) })
            RowValue("มุมเอียง", data.compass?.value?.rollDeg?.let { "%.1f°".format(Locale.getDefault(), it) })
            RowValue("ดาวเทียมที่ใช้", data.satellites?.value?.inUse?.toString())
            RowValue("ดาวเทียมที่มองเห็น", data.satellites?.value?.inView?.toString())
        } }
        item { Section("ประตูและไฟ") {
            RowValue("ฝากระโปรง", data.doors?.value?.hoodOpen?.let { if (it) "เปิด" else "ปิด" })
            RowValue("ท้ายรถ", data.doors?.value?.trunkOpen?.let { if (it) "เปิด" else "ปิด" })
            data.doors?.value?.doorsOpen?.forEachIndexed { index, open ->
                RowValue("ประตู ${index + 1}", if (open) "เปิด" else "ปิด")
            }
            RowValue("สถานะประตูรวม", data.doors?.value?.let { if (it.anyOpen) "มีประตู/ฝาปิดเปิดอยู่" else "ปิดทั้งหมด" })
            RowValue("ไฟหน้า", data.lights?.value?.headLights?.let {
                when (it) { CarData.HeadLights.OFF -> "ปิด"; CarData.HeadLights.ON -> "เปิด"; CarData.HeadLights.HIGH -> "ไฟสูง" }
            })
            RowValue("ไฟเลี้ยว", data.lights?.value?.turn?.let {
                when (it) { CarData.Turn.NONE -> "ไม่ทำงาน"; CarData.Turn.LEFT -> "ซ้าย"; CarData.Turn.RIGHT -> "ขวา" }
            })
            RowValue("ไฟฉุกเฉิน", data.lights?.value?.hazard?.let { if (it) "เปิด" else "ปิด" })
            RowValue("ผู้โดยสาร", data.passengerPresent?.value?.let { if (it) "ตรวจพบ" else "ไม่พบ" })
            RowValue("บัตรทางด่วน", data.tollCardPresent?.value?.let { if (it) "มีบัตร" else "ไม่มีบัตร" })
        } }
        item { Section("แรงดันลมยาง") {
            val tyres = data.tirePressuresKpa?.value
            if (tyres.isNullOrEmpty()) RowValue("สถานะ", null)
            else tyres.forEachIndexed { i, p -> RowValue("ยาง ${i + 1}", "%.1f kPa".format(Locale.getDefault(), p)) }
        } }
        item { Section("ระบบช่วยระบุตำแหน่งและการเคลื่อนที่") {
            RowValue("มุมพวงมาลัย", data.deadReckoning?.value?.steeringAngleDeg?.let { "%.1f°".format(Locale.getDefault(), it) })
            data.deadReckoning?.value?.wheelSpeedsMps?.forEachIndexed { index, value ->
                RowValue("ความเร็วล้อ ${index + 1}", "%.1f กม./ชม.".format(Locale.getDefault(), value * 3.6f))
            }
            VectorRows("ความเร่ง", data.accelerometer?.value, "m/s²")
            VectorRows("ความเร็วเชิงมุม", data.gyroscope?.value, "rad/s")
        } }
        item { Section("ระบบวินิจฉัย (DTC / OBD-II)") {
            when {
                !data.connected -> RowValue("สถานะ", "ยังไม่เชื่อมต่อ")
                data.diagnostics == null -> RowValue("สถานะ", "รถยังไม่ส่งข้อมูล DTC")
                dtcs.isEmpty() -> RowValue("ผลตรวจ", "ไม่พบรหัสขัดข้อง")
                else -> dtcs.forEach { d ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text("${d.code} · ${d.raw}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(d.description ?: "ไม่มีคำอธิบายใน Catalogue")
                        Text("${d.family} · ${if (d.generic) "รหัสมาตรฐาน" else "รหัสเฉพาะผู้ผลิต"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } }
        item {
            Text(
                "แสดงเฉพาะข้อมูลที่รถและ Head Unit ส่งผ่าน Android Auto (AAP) รองรับ ค่า — หมายถึงยังไม่มีข้อมูล ไม่ได้หมายความว่ารถเสีย " +
                    "ค่าบางรายการอาจไม่รองรับหรือไม่ได้ส่งจากรถแต่ละรุ่น",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable private fun VectorRows(label: String, vector: CarData.Vector3?, unit: String) {
    RowValue("$label · X", vector?.x?.let { "%.3f $unit".format(Locale.getDefault(), it) })
    RowValue("$label · Y", vector?.y?.let { "%.3f $unit".format(Locale.getDefault(), it) })
    RowValue("$label · Z", vector?.z?.let { "%.3f $unit".format(Locale.getDefault(), it) })
}

@Composable private fun Metric(label: String, value: String, unit: String, modifier: Modifier) {
    Card(modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (unit.isNotEmpty()) Text(unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable private fun RowValue(label: String, value: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value ?: "—", fontWeight = FontWeight.Medium)
    }
}
