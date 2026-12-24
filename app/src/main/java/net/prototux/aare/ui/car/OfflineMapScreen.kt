package net.prototux.aare.ui.car

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import org.mapsforge.map.reader.MapFile
import java.io.File

object OfflineMaps {
    fun dir(context: Context): File = File(context.getExternalFilesDir(null), "offline-maps").apply { mkdirs() }
    fun downloaded(context: Context): List<File> =
        dir(context).listFiles { f -> f.isFile && f.name.endsWith(".map") }?.sortedBy { it.name } ?: emptyList()
    fun hasAny(context: Context): Boolean = downloaded(context).isNotEmpty()
    fun boundingBox(file: File): org.mapsforge.core.model.BoundingBox? = runCatching {
        val mf = MapFile(file)
        try { mf.boundingBox() } finally { mf.close() }
    }.getOrNull()
    fun center(file: File): Pair<Double, Double>? = boundingBox(file)?.centerPoint?.let { it.latitude to it.longitude }
}

/** Offline map with region selection, zoom controls and GPS recentering. No route/search engine yet. */
@Composable
fun OfflineMapScreen(modifier: Modifier) {
    val context = LocalContext.current
    val maps = remember { OfflineMaps.downloaded(context) }
    var mapFile by remember(maps) { mutableStateOf(maps.firstOrNull()) }
    var menuExpanded by remember { mutableStateOf(false) }
    val live by rememberGpsLatLon()

    if (mapFile == null) {
        Box(modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
            Text("ยังไม่มีแผนที่ Offline กรุณาดาวน์โหลดจากการตั้งค่าบนจอรถ",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val selectedMap = mapFile!!
    val bbox = remember(selectedMap) { OfflineMaps.boundingBox(selectedMap) }
    val fallback = bbox?.centerPoint?.let { it.latitude to it.longitude } ?: (0.0 to 0.0)
    val inBounds = live != null && bbox?.contains(org.mapsforge.core.model.LatLong(live!!.first, live!!.second)) == true
    val center = if (inBounds) live!! else fallback
    val zoom = remember(selectedMap) { mutableIntStateOf(if (inBounds) 15 else 8) }
    var followGps by remember(selectedMap) { mutableStateOf(inBounds) }

    LaunchedEffect(selectedMap, inBounds) {
        if (inBounds) zoom.intValue = 15
        else if (live == null && zoom.intValue > 8) zoom.intValue = 8
    }

    Box(modifier.fillMaxSize()) {
        key(selectedMap.absolutePath) {
            OfflineMapView(selectedMap, center.first, center.second, zoom.intValue.coerceIn(3, 20).toByte(), followGps, Modifier.fillMaxSize())
        }

        Surface(Modifier.align(Alignment.TopStart).padding(10.dp), shape = MaterialTheme.shapes.large,
            shadowElevation = 5.dp, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
            Column {
                TextButton(onClick = { menuExpanded = true }) {
                    Text(selectedMap.name.removeSuffix(".map").replace('-', ' ').replaceFirstChar { it.uppercase() } + " ▾",
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    maps.forEach { file ->
                        DropdownMenuItem(
                            text = { Text(file.name.removeSuffix(".map").replace('-', ' ').replaceFirstChar { it.uppercase() }) },
                            onClick = { mapFile = file; menuExpanded = false },
                        )
                    }
                }
            }
        }

        Surface(Modifier.align(Alignment.BottomEnd).padding(10.dp), shape = MaterialTheme.shapes.large,
            shadowElevation = 5.dp, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
            Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = { zoom.intValue = (zoom.intValue + 1).coerceAtMost(20) }) { Text("+") }
                Text("${zoom.intValue}", style = MaterialTheme.typography.labelMedium)
                Button(onClick = { zoom.intValue = (zoom.intValue - 1).coerceAtLeast(3) }) { Text("−") }
            }
        }

        Surface(Modifier.align(Alignment.BottomStart).padding(10.dp), shape = MaterialTheme.shapes.large,
            shadowElevation = 5.dp, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Button(onClick = { followGps = !followGps }, enabled = inBounds) {
                    Text(if (followGps) "หยุดติดตาม GPS" else "ติดตาม GPS")
                }
                Button(onClick = { if (inBounds) { followGps = true; zoom.intValue = 15 } }, enabled = inBounds) {
                    Text("ตำแหน่งฉัน")
                }
                Text(
                    when { !inBounds -> "GPS อยู่นอกพื้นที่แผนที่"; followGps -> "กำลังติดตามตำแหน่ง"; else -> "เลื่อนแผนที่ได้อิสระ" },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun rememberGpsLatLon(): State<Pair<Double, Double>?> {
    val context = LocalContext.current
    val state = remember { mutableStateOf<Pair<Double, Double>?>(null) }
    DisposableEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (!granted || lm == null) onDispose { }
        else {
            runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }
                .getOrNull()?.let { state.value = it.latitude to it.longitude }
            val listener = LocationListener { loc -> state.value = loc.latitude to loc.longitude }
            val ok = runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 2f, listener) }.isSuccess
            onDispose { if (ok) runCatching { lm.removeUpdates(listener) } }
        }
    }
    return state
}
