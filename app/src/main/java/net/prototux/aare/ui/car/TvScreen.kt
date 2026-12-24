package net.prototux.aare.ui.car

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.view.ViewGroup
import android.view.Display
import android.view.LayoutInflater
import android.util.Xml
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Player
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import net.prototux.aare.R
import net.prototux.aare.host.templates.CarKeyboard
import net.prototux.aare.host.templates.KeyboardMode
import net.prototux.aare.host.templates.KeyboardSink
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.material.icons.rounded.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection
import java.io.InputStream
import java.net.URLConnection
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.TimeZone

private enum class TvEditField { SourceName, SourceUrl, EpgUrl }

private data class TvSource(val id: String, val name: String, val location: String, val epgUrl: String = "")
private data class TvProgramme(val channelId: String, val title: String, val description: String, val startMs: Long, val stopMs: Long)
private data class TvChannel(
    val name: String, val url: String, val group: String, val logo: String,
    val tvgId: String, val sourceId: String,
    val requestHeaders: Map<String, String> = emptyMap(),
)

@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
internal fun TvScreen(context: Context, modifier: Modifier = Modifier) {
    val appContext = context.applicationContext
    // Use the actual Compose host View: CarRuntime.context is not guaranteed to be
    // display-associated, while this View is attached to the phone or Presentation display.
    val hostView = LocalView.current
    val useCarKeyboard = hostView.display?.displayId?.let { it != Display.DEFAULT_DISPLAY } == true
    val sources = remember { mutableStateListOf<TvSource>().apply { addAll(loadTvSources(appContext)) } }
    val channels = remember { mutableStateListOf<TvChannel>() }
    val programmes = remember { mutableStateMapOf<String, List<TvProgramme>>() }
    var selected by remember { mutableStateOf<TvChannel?>(null) }
    var selectedGroup by remember { mutableStateOf("ทั้งหมด") }
    var editingSource by remember { mutableStateOf<TvSource?>(null) }
    var editEpgUrl by remember { mutableStateOf("") }
    var sourceName by remember { mutableStateOf("") }
    var sourceUrl by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var showSources by remember { mutableStateOf(false) }
    var showChannelList by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }
    var showUrlEditor by remember { mutableStateOf(false) }
    var selectedSourceId by remember { mutableStateOf("ทั้งหมด") }
    var sourceMenuExpanded by remember { mutableStateOf(false) }
    var playerControllerVisible by remember { mutableStateOf(false) }
    var showPlayerSettings by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var trackDialogType by remember { mutableIntStateOf(C.TRACK_TYPE_VIDEO) }
    val playbackSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    val urlFocusRequester = remember { FocusRequester() }
    var activeEditField by remember { mutableStateOf<TvEditField?>(null) }
    var tvKeyboardVisible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tvKeyboardSink = remember {
        object : KeyboardSink {
            override fun type(text: String) {
                when (activeEditField) {
                    TvEditField.SourceName -> sourceName += text
                    TvEditField.SourceUrl -> sourceUrl += text
                    TvEditField.EpgUrl -> epgUrl += text
                    null -> Unit
                }
            }
            override fun backspace() {
                when (activeEditField) {
                    TvEditField.SourceName -> if (sourceName.isNotEmpty()) sourceName = sourceName.dropLast(1)
                    TvEditField.SourceUrl -> if (sourceUrl.isNotEmpty()) sourceUrl = sourceUrl.dropLast(1)
                    TvEditField.EpgUrl -> if (epgUrl.isNotEmpty()) epgUrl = epgUrl.dropLast(1)
                    null -> Unit
                }
            }
            override fun submit() { tvKeyboardVisible = false }
            override fun hide() {
                tvKeyboardVisible = false
                activeEditField = null
            }
        }
    }
    val player = remember {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Mereview IPTV")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(NETWORK_CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(NETWORK_READ_TIMEOUT_MS)
        val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
        ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
    }

    fun persist() = saveTvSources(appContext, sources)
    suspend fun reload(sourceSnapshot: List<TvSource> = sources.toList()) {
        loading = true
        error = null
        try {
            val result = withContext(Dispatchers.IO) {
                val failures = ArrayList<String>()
                val parsed = sourceSnapshot.flatMap { source ->
                    runCatching { loadM3u(appContext, source) }.getOrElse {
                        failures += "${source.name}: ${it.message ?: "โหลดไม่สำเร็จ"}"
                        emptyList()
                    }
                }
                val guide = sourceSnapshot.filter { it.epgUrl.isNotBlank() }.flatMap { source ->
                    runCatching { loadXmlTv(source.epgUrl) }.getOrElse {
                        failures += "${source.name} (EPG): ${it.message ?: "โหลดไม่สำเร็จ"}"
                        emptyList()
                    }
                }.groupBy { it.channelId }
                Triple(parsed, guide, failures)
            }
            channels.clear()
            channels.addAll(result.first)
            programmes.clear()
            programmes.putAll(result.second)
            val groups = result.first.map { it.group }.distinct()
            if (selectedGroup !in groups && selectedGroup != "ทั้งหมด") selectedGroup = "ทั้งหมด"
            if (selected != null && result.first.none { it.url == selected?.url }) selected = null
            error = result.third.takeIf { it.isNotEmpty() }?.joinToString("\n")
        } finally {
            loading = false
        }
    }

    DisposableEffect(appContext) {
        val prefs = appContext.getSharedPreferences("mereview_tv", Context.MODE_PRIVATE)
        val preferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "sources") {
                val latest = loadTvSources(appContext)
                if (latest != sources.toList()) {
                    sources.clear()
                    sources.addAll(latest)
                    if (selectedSourceId != "ทั้งหมด" && latest.none { it.id == selectedSourceId }) selectedSourceId = "ทั้งหมด"
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val uriText = intent?.getStringExtra(M3U_PICKER_URI) ?: return
                val uri = Uri.parse(uriText)
                val name = queryDisplayName(appContext, uri).ifBlank { "Playlist M3U" }
                if (sources.none { it.location == uriText }) {
                    sources.add(TvSource("file-${System.currentTimeMillis()}", name, uriText))
                    persist()
                }
            }
        }
        ContextCompat.registerReceiver(appContext, receiver, IntentFilter(M3U_PICKER_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { appContext.unregisterReceiver(receiver) }
            prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        }
    }

    LaunchedEffect(showUrlEditor) {
        if (showUrlEditor) {
            // Focus the URL field; the in-car keyboard is drawn in this Presentation.
            kotlinx.coroutines.yield()
            runCatching { urlFocusRequester.requestFocus() }
            if (useCarKeyboard) {
                activeEditField = TvEditField.SourceUrl
                tvKeyboardVisible = true
            }
        } else {
            tvKeyboardVisible = false
            activeEditField = null
        }
    }

    LaunchedEffect(sources.map { "${it.id}|${it.location}|${it.epgUrl}" }) {
        if (sources.isNotEmpty()) reload(sources.toList())
        else { channels.clear(); programmes.clear(); selected = null }
    }
    LaunchedEffect(selected?.url) {
        playbackError = null
        val channel = selected ?: return@LaunchedEffect
        runCatching {
            val cleanPath = channel.url.substringBefore('?').substringBefore('#')
            val item = MediaItem.Builder().setUri(channel.url).apply {
                when {
                    cleanPath.endsWith(".m3u8", true) -> setMimeType(MimeTypes.APPLICATION_M3U8)
                    cleanPath.endsWith(".ts", true) -> setMimeType(MimeTypes.VIDEO_MP2T)
                }
            }.build()
            val channelHttpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(channel.requestHeaders["User-Agent"] ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Mereview IPTV")
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(NETWORK_CONNECT_TIMEOUT_MS)
                .setReadTimeoutMs(NETWORK_READ_TIMEOUT_MS)
                .setDefaultRequestProperties(channel.requestHeaders.filterKeys { !it.equals("User-Agent", true) })
            val channelSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext, channelHttpFactory))
            player.setMediaSource(channelSourceFactory.createMediaSource(item))
            player.prepare()
            player.playWhenReady = true
        }.onFailure { error = it.message }
    }
    val playerListener = remember {
        object : Player.Listener {
            override fun onPlayerError(playbackException: PlaybackException) {
                playbackError = "เปิดช่องไม่ได้: ${playbackException.errorCodeName} · ${playbackException.message ?: "ตรวจสอบ URL/รูปแบบสตรีม"}"
            }
        }
    }
    DisposableEffect(player, playerListener) {
        player.addListener(playerListener)
        onDispose {
            player.removeListener(playerListener)
            player.release()
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().clipToBounds().background(MaterialTheme.colorScheme.background)) {
        val drawerWidth = if (maxWidth < 600.dp) 0.82f else 0.56f
        if (selected != null) {
            // The video always owns the complete TV canvas. Lists and controls are overlays,
            // never a second row that pushes or crops the video.
            TvPlayerView(
                player = player,
                modifier = Modifier.fillMaxSize(),
                onControllerVisibilityChanged = {
                    playerControllerVisible = it
                    // Keep Compose settings open independently of the controller visibility callback.
                },
                keepControllerVisible = showPlayerSettings || showSpeedMenu || showTrackDialog,
                onSettingsClick = { showPlayerSettings = true; showSpeedMenu = false }
            )

            if (playerControllerVisible) {
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth()
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(selected?.name.orEmpty(), color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showChannelList = !showChannelList; fullScreen = false }) {
                        Text(if (showChannelList) "ซ่อนรายการ" else "ช่อง", color = androidx.compose.ui.graphics.Color.White)
                    }
                    TextButton(onClick = { fullScreen = !fullScreen; showChannelList = false }) {
                        Text(if (fullScreen) "ออกเต็มจอ" else "เต็มจอ", color = androidx.compose.ui.graphics.Color.White)
                    }
                    TextButton(onClick = { player.pause(); selected = null; showChannelList = false; fullScreen = false; showPlayerSettings = false }) {
                        Text("ปิด", color = androidx.compose.ui.graphics.Color.White)
                    }
                }
                playbackError?.let {
                    Text(it, color = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.align(Alignment.BottomStart)
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f))
                            .padding(8.dp), maxLines = 2)
                }
            }

            if (showPlayerSettings) {
                TvInlineDialog(
                    onDismissRequest = { showPlayerSettings = false },
                    title = { Text("ตั้งค่าการเล่น") },
                    text = {
                        Column {
                            TextButton(
                                onClick = {
                                    trackDialogType = C.TRACK_TYPE_VIDEO
                                    showPlayerSettings = false
                                    showTrackDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("ความละเอียด", modifier = Modifier.fillMaxWidth()) }
                            TextButton(
                                onClick = {
                                    trackDialogType = C.TRACK_TYPE_AUDIO
                                    showPlayerSettings = false
                                    showTrackDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("เสียง / Audio", modifier = Modifier.fillMaxWidth()) }
                            TextButton(
                                onClick = {
                                    showPlayerSettings = false
                                    showSpeedMenu = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("ความเร็วในการเล่น", modifier = Modifier.fillMaxWidth()) }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showPlayerSettings = false }) { Text("ปิด") }
                    }
                )
            }

            if (showSpeedMenu) {
                TvInlineDialog(
                    onDismissRequest = { showSpeedMenu = false },
                    title = { Text("ความเร็วในการเล่น") },
                    text = {
                        Column {
                            playbackSpeeds.forEach { speed ->
                                TextButton(
                                    onClick = {
                                        player.setPlaybackSpeed(speed)
                                        showSpeedMenu = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (player.playbackParameters.speed == speed) "✓  ${speed}x" else "${speed}x",
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showSpeedMenu = false }) { Text("ปิด") }
                    }
                )
            }

            if (showChannelList && !fullScreen) {
                Column(
                    Modifier.align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .widthIn(max = 460.dp)
                        .fillMaxWidth(drawerWidth)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                        .padding(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("รายการช่อง", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showChannelList = false }) { Text("ปิด") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("รายการ:", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(6.dp))
                        Box {
                            TextButton(onClick = { sourceMenuExpanded = true }) {
                                Text(sources.firstOrNull { it.id == selectedSourceId }?.name ?: "ทั้งหมด")
                            }
                            DropdownMenu(expanded = sourceMenuExpanded, onDismissRequest = { sourceMenuExpanded = false }) {
                                DropdownMenuItem(text = { Text("ทั้งหมด") }, onClick = {
                                    selectedSourceId = "ทั้งหมด"; sourceMenuExpanded = false
                                })
                                sources.forEach { src ->
                                    DropdownMenuItem(text = { Text(src.name, maxLines = 1) }, onClick = {
                                        selectedSourceId = src.id; sourceMenuExpanded = false
                                    })
                                }
                            }
                        }
                    }
                    val sourceChannels = channels.filter { selectedSourceId == "ทั้งหมด" || it.sourceId == selectedSourceId }
                    val groups = listOf("ทั้งหมด") + sourceChannels.map { it.group }.filter { it.isNotBlank() }.distinct().sorted()
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(groups) { group ->
                            FilterChip(selected = selectedGroup == group, onClick = { selectedGroup = group },
                                label = { Text(group, maxLines = 1) })
                        }
                    }
                    val visible = sourceChannels.filter { selectedGroup == "ทั้งหมด" || it.group == selectedGroup }
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 4.dp)) {
                        items(visible, key = { it.sourceId + "|" + it.url }) { channel ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                    .background(if (selected?.url == channel.url) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                        RoundedCornerShape(9.dp))
                                    .clickable {
                                        selected = channel
                                        showChannelList = false
                                        fullScreen = false
                                    }.padding(horizontal = 9.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChannelLogo(channel.logo)
                                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                    Text(channel.name, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Text(channel.group.ifBlank { "ช่องทีวี" }, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.LiveTv, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text("TV", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("โทรทัศน์ผ่านอินเทอร์เน็ต · IPTV", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { showSources = !showSources; showUrlEditor = false }) {
                        Icon(Icons.Rounded.Add, "จัดการแหล่งรายการ")
                    }
                    IconButton(onClick = { scope.launch { reload() } }, enabled = !loading) {
                        Icon(Icons.Rounded.Refresh, "รีเฟรช")
                    }
                }

                if (showSources) {
                    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("แหล่งรายการช่อง", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { showSources = false; showUrlEditor = false }) { Text("เสร็จสิ้น") }
                            }
                            sources.forEach { source ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(source.name, fontWeight = FontWeight.Medium, maxLines = 1)
                                        Text(source.location, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { selectedSourceId = source.id; showSources = false }) { Text("เลือก") }
                                    IconButton(onClick = { editingSource = source; editEpgUrl = source.epgUrl }) {
                                        Icon(Icons.Rounded.Edit, "แก้ไขแหล่งรายการ")
                                    }
                                    IconButton(onClick = {
                                        sources.remove(source); persist()
                                        if (selectedSourceId == source.id) selectedSourceId = "ทั้งหมด"
                                    }) { Icon(Icons.Rounded.Delete, "ลบแหล่งรายการ") }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    appContext.startActivity(Intent(appContext, M3uFilePickerActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }) { Text("เลือกไฟล์ M3U") }
                                OutlinedButton(onClick = {
                                    sourceName = ""; sourceUrl = ""; epgUrl = ""; showUrlEditor = true
                                }) { Text("เพิ่ม URL") }
                            }
                            if (showUrlEditor) {
                                HorizontalDivider()
                                OutlinedTextField(
                                    value = sourceName, onValueChange = { sourceName = it }, readOnly = useCarKeyboard,
                                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused && useCarKeyboard) { activeEditField = TvEditField.SourceName; tvKeyboardVisible = true } },
                                    label = { Text("ชื่อรายการ") }, singleLine = true
                                )
                                OutlinedTextField(
                                    value = sourceUrl, onValueChange = { sourceUrl = it }, readOnly = useCarKeyboard,
                                    modifier = Modifier.fillMaxWidth().focusRequester(urlFocusRequester)
                                        .onFocusChanged { if (it.isFocused && useCarKeyboard) { activeEditField = TvEditField.SourceUrl; tvKeyboardVisible = true } },
                                    label = { Text("M3U URL") },
                                    placeholder = { Text("https://example.com/playlist.m3u") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = epgUrl, onValueChange = { epgUrl = it }, readOnly = useCarKeyboard,
                                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused && useCarKeyboard) { activeEditField = TvEditField.EpgUrl; tvKeyboardVisible = true } },
                                    label = { Text("XMLTV / EPG URL (ไม่บังคับ)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                    singleLine = true
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        val cleanUrl = sourceUrl.trim()
                                        if (cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true)) {
                                            sources.add(TvSource("url-${System.currentTimeMillis()}",
                                                sourceName.trim().ifBlank { "IPTV" }, cleanUrl, epgUrl.trim()))
                                            persist()
                                            selectedSourceId = sources.last().id
                                            showUrlEditor = false
                                            tvKeyboardVisible = false
                                            activeEditField = null
                                            showSources = false
                                            sourceName = ""; sourceUrl = ""; epgUrl = ""
                                        } else error = "กรุณาระบุ URL ที่ขึ้นต้นด้วย http:// หรือ https://"
                                    }) { Text("บันทึก URL") }
                                    TextButton(onClick = { showUrlEditor = false; tvKeyboardVisible = false; activeEditField = null }) { Text("ยกเลิก") }
                                }
                                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }
                }

                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                (playbackError ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(10.dp)) }
                val sourceChannels = channels.filter { selectedSourceId == "ทั้งหมด" || it.sourceId == selectedSourceId }
                val groups = listOf("ทั้งหมด") + sourceChannels.map { it.group }.filter { it.isNotBlank() }.distinct().sorted()
                androidx.compose.foundation.lazy.LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(groups) { group ->
                        FilterChip(selected = selectedGroup == group, onClick = { selectedGroup = group }, label = { Text(group) })
                    }
                }
                val visible = sourceChannels.filter { selectedGroup == "ทั้งหมด" || it.group == selectedGroup }
                if (visible.isEmpty() && !loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (sources.isEmpty()) "เพิ่มไฟล์ M3U หรือ URL เพื่อเริ่มดู TV" else "ไม่พบช่องในรายการนี้",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        items(visible, key = { it.sourceId + "|" + it.url }) { channel ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(10.dp))
                                    .clickable { selected = channel; showChannelList = false; fullScreen = false }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChannelLogo(channel.logo)
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(channel.name, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Text(channel.group.ifBlank { "ช่องทีวี" }, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Icon(Icons.Rounded.PlayArrow, "เล่น", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
        if (useCarKeyboard && tvKeyboardVisible && showUrlEditor) {
            // This keyboard is part of the same Presentation/VirtualDisplay frame.
            // The phone's system IME is a separate system window and is not guaranteed
            // to be captured into the head-unit video stream.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Color(0xFF121B27))
            ) {
                CarKeyboard(
                    mode = KeyboardMode.Text,
                    sink = tvKeyboardSink,
                    submitIcon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                    modifier = Modifier.fillMaxWidth(),
                    keyHeight = 28.dp,
                    extendedSymbols = true,
                )
            }
        }

    }

    val availableTrackGroups = player.currentTracks.groups.filter { it.type == trackDialogType }
    if (showTrackDialog) {
        TvInlineDialog(
            onDismissRequest = { showTrackDialog = false },
            title = { Text(if (trackDialogType == C.TRACK_TYPE_VIDEO) "เลือกความละเอียด" else "เลือกเสียง") },
            text = {
                Column {
                    TextButton(onClick = {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(trackDialogType).build()
                        showTrackDialog = false
                    }) { Text("อัตโนมัติ") }
                    if (availableTrackGroups.isEmpty()) {
                        Text("สตรีมนี้ไม่มีตัวเลือก ${if (trackDialogType == C.TRACK_TYPE_VIDEO) "ความละเอียด" else "เสียง"}")
                    }
                    availableTrackGroups.forEach { group ->
                        (0 until group.length).filter { group.isTrackSupported(it) }.forEach { trackIndex ->
                            val format = group.getTrackFormat(trackIndex)
                            val label = if (trackDialogType == C.TRACK_TYPE_VIDEO) {
                                if (format.width > 0 && format.height > 0) "${format.width} × ${format.height}" else format.label ?: "วิดีโอ ${trackIndex + 1}"
                            } else {
                                format.label ?: format.language ?: "เสียง ${trackIndex + 1}"
                            }
                            TextButton(onClick = {
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex)))
                                    .build()
                                showTrackDialog = false
                            }) { Text(label) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTrackDialog = false }) { Text("ปิด") } }
        )
    }

    editingSource?.let { source ->
        TvInlineDialog(
            onDismissRequest = { editingSource = null },
            title = { Text("ตั้งค่าแหล่งรายการ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(source.name, fontWeight = FontWeight.SemiBold)
                    Text(source.location, style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(editEpgUrl, { editEpgUrl = it }, label = { Text("XMLTV / EPG URL") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val index = sources.indexOfFirst { it.id == source.id }
                    if (index >= 0) sources[index] = source.copy(epgUrl = editEpgUrl.trim())
                    persist()
                    editingSource = null
                }) { Text("บันทึก") }
            },
            dismissButton = { TextButton(onClick = { editingSource = null }) { Text("ยกเลิก") } }
        )
    }

}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun TvPlayerView(
    player: ExoPlayer,
    modifier: Modifier,
    keepControllerVisible: Boolean,
    onControllerVisibilityChanged: (Boolean) -> Unit,
    onSettingsClick: () -> Unit
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> (LayoutInflater.from(ctx).inflate(R.layout.view_tv_player, null, false) as PlayerView).apply {
            this.player = player
            findViewById<android.view.View>(R.id.tv_settings_button)?.setOnClickListener { onSettingsClick() }
            setControllerShowTimeoutMs(3_000)
            setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility: Int ->
                onControllerVisibilityChanged(visibility == android.view.View.VISIBLE)
            })
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        } },
        update = {
            it.player = player
            it.findViewById<android.view.View>(R.id.tv_settings_button)?.setOnClickListener { onSettingsClick() }
            it.setControllerShowTimeoutMs(if (keepControllerVisible) 0 else 3_000)
            if (keepControllerVisible) it.showController()
            it.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility: Int ->
                onControllerVisibilityChanged(visibility == android.view.View.VISIBLE)
            })
        }
    )
}


@Composable
private fun TvInlineDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable RowScope.() -> Unit,
    dismissButton: (@Composable RowScope.() -> Unit)? = null,
) {
    // Render inside the existing car-display Compose surface. Android Dialog creates
    // a separate application-type window, which is invalid for the car display's
    // presentation window context (type 2030).
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.58f))
            .clickable(onClick = onDismissRequest),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 440.dp)
                .clickable(onClick = {}),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 18.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProvideTextStyle(MaterialTheme.typography.titleLarge) { title() }
                text()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dismissButton?.invoke(this)
                    confirmButton()
                }
            }
        }
    }
}

private fun loadTvSources(context: Context): List<TvSource> {
    val raw = context.getSharedPreferences("mereview_tv", Context.MODE_PRIVATE).getString("sources", "[]") ?: "[]"
    return runCatching {
        val a = JSONArray(raw)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            TvSource(o.getString("id"), o.getString("name"), o.getString("location"), o.optString("epgUrl"))
        }
    }.getOrDefault(emptyList())
}

private fun saveTvSources(context: Context, sources: List<TvSource>) {
    val a = JSONArray()
    sources.forEach { s -> a.put(JSONObject().put("id", s.id).put("name", s.name).put("location", s.location).put("epgUrl", s.epgUrl)) }
    context.getSharedPreferences("mereview_tv", Context.MODE_PRIVATE).edit().putString("sources", a.toString()).apply()
}

private suspend fun loadM3u(context: Context, source: TvSource): List<TvChannel> {
    val text = if (source.location.startsWith("content://")) {
        context.contentResolver.openInputStream(Uri.parse(source.location))?.use { readBoundedText(it, MAX_PLAYLIST_CHARS) }
            ?: error("เปิดไฟล์ M3U ไม่ได้: ${source.name}")
    } else {
        val connection = URL(source.location).openConnection().apply {
            connectTimeout = NETWORK_CONNECT_TIMEOUT_MS
            readTimeout = NETWORK_READ_TIMEOUT_MS
            if (this is HttpURLConnection) instanceFollowRedirects = true
        }
        connection.getInputStream().use { readBoundedText(it, MAX_PLAYLIST_CHARS) }
    }
    val result = ArrayList<TvChannel>()
    var name = ""
    var group = ""
    var logo = ""
    var tvgId = ""
    val requestHeaders = linkedMapOf<String, String>()
    val base = runCatching { URL(source.location) }.getOrNull()
    text.lineSequence().forEach { raw ->
        val line = raw.trim().removePrefix("\uFEFF")
        if (line.startsWith("#EXTINF", true)) {
            name = line.substringAfterLast(',').trim().ifBlank { "ช่องทีวี" }
            fun attr(key: String): String = Regex("(?:^|\\s)" + key + "=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(line)?.groupValues?.getOrNull(1).orEmpty()
            group = attr("group-title")
            logo = attr("tvg-logo")
            tvgId = attr("tvg-id")
            requestHeaders.clear()
        } else if (line.startsWith("#EXTVLCOPT:", true)) {
            val option = line.substringAfter(":")
            val key = option.substringBefore("=").trim().lowercase(Locale.ROOT)
            val value = option.substringAfter("=", "").trim()
            when (key) {
                "http-user-agent" -> if (value.isNotBlank()) requestHeaders["User-Agent"] = value
                "http-referrer", "http-referer" -> if (value.isNotBlank()) requestHeaders["Referer"] = value
            }
        } else if (line.isNotEmpty() && !line.startsWith("#")) {
            val resolved = runCatching { base?.let { URL(it, line).toString() } ?: line }.getOrDefault(line)
            result += TvChannel(name.ifBlank { resolved.substringAfterLast('/').ifBlank { "ช่องทีวี" } }, resolved, group, logo, tvgId, source.id, requestHeaders.toMap())
            name = ""; group = ""; logo = ""; tvgId = ""; requestHeaders.clear()
        }
    }
    return result
}


private fun loadXmlTv(location: String): List<TvProgramme> {
    val connection = URL(location).openConnection().apply {
        connectTimeout = NETWORK_CONNECT_TIMEOUT_MS
        readTimeout = NETWORK_READ_TIMEOUT_MS
    }
    val stream = connection.getInputStream()
    val input = if (location.substringBefore('?').endsWith(".gz", true)) java.util.zip.GZIPInputStream(stream) else stream
    input.use { source ->
        val parser = Xml.newPullParser()
        parser.setInput(source, "UTF-8")
        val out = ArrayList<TvProgramme>()
        var channel = ""
        var start = 0L
        var stop = 0L
        var title = ""
        var description = ""
        var currentTag = ""
        var event = false
        while (parser.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                org.xmlpull.v1.XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (parser.name == "programme") {
                        event = true
                        channel = parser.getAttributeValue(null, "channel").orEmpty()
                        start = parseXmlTvTime(parser.getAttributeValue(null, "start"))
                        stop = parseXmlTvTime(parser.getAttributeValue(null, "stop"))
                        title = ""
                        description = ""
                    }
                }
                org.xmlpull.v1.XmlPullParser.TEXT -> if (event) {
                    when (currentTag) {
                        "title" -> title += parser.text.orEmpty()
                        "desc" -> description += parser.text.orEmpty()
                    }
                }
                org.xmlpull.v1.XmlPullParser.END_TAG -> if (parser.name == "programme") {
                    if (channel.isNotBlank() && title.isNotBlank() && stop > start) {
                        out += TvProgramme(channel, title.trim(), description.trim(), start, stop)
                    }
                    event = false
                }
            }
            parser.next()
        }
        return out
    }
}

internal const val M3U_PICKER_ACTION = "net.prototux.aare.action.M3U_PICKED"
internal const val M3U_PICKER_URI = "m3u_uri"
private const val NETWORK_CONNECT_TIMEOUT_MS = 12_000
private const val NETWORK_READ_TIMEOUT_MS = 15_000
private const val MAX_PLAYLIST_CHARS = 8 * 1024 * 1024

private fun readBoundedText(input: InputStream, maxChars: Int): String {
    val reader = input.bufferedReader()
    val out = StringBuilder()
    val buffer = CharArray(8192)
    while (true) {
        val count = reader.read(buffer)
        if (count < 0) break
        if (out.length + count > maxChars) error("ไฟล์ Playlist ใหญ่เกิน 8 MB")
        out.append(buffer, 0, count)
    }
    return out.toString()
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
        }.orEmpty()
    }.getOrDefault("")
}

private fun parseXmlTvTime(value: String?): Long {
    if (value.isNullOrBlank()) return 0L
    return runCatching {
        val format = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        format.parse(value.trim())?.time ?: 0L
    }.getOrDefault(0L)
}

@Composable
private fun ChannelLogo(location: String) {
    var bitmap by remember(location) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(location) {
        bitmap = if (location.startsWith("http://") || location.startsWith("https://")) {
            withContext(Dispatchers.IO) {
                runCatching {
                    (URL(location).openConnection() as? HttpURLConnection)?.apply {
                        connectTimeout = NETWORK_CONNECT_TIMEOUT_MS
                        readTimeout = NETWORK_READ_TIMEOUT_MS
                    }?.let { connection -> connection.getInputStream().use { BitmapFactory.decodeStream(it) } }
                }.getOrNull()
            }
        } else null
    }
    if (bitmap != null) {
        Image(bitmap!!.asImageBitmap(), contentDescription = null, modifier = Modifier.size(42.dp))
    } else {
        Icon(Icons.Rounded.LiveTv, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
    }
}
