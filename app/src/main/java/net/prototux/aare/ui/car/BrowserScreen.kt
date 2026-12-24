package net.prototux.aare.ui.car

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import net.prototux.aare.host.CarRuntime
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

private data class MereviewFavorite(val name: String, val url: String)

/** Mereview Browser: in-car Thai/English keyboard, persistent bookmarks and HTML5 fullscreen video. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    runtime: CarRuntime,
    modifier: Modifier = Modifier,
    initialUrl: String = "https://www.google.com",
    screenTitle: String = "Mereview Browser",
    allowGeolocation: Boolean = false,
    dedicatedToolbar: Boolean = false,
    onTouchActivity: (() -> Unit)? = null,
) {
    val webRef = remember { arrayOfNulls<WebView>(1) }
    val backHandlerRef = remember { arrayOfNulls<() -> Boolean>(1) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val dark = Color.rgb(16, 24, 23)
            val bar = Color.rgb(27, 40, 38)
            val accent = Color.rgb(61, 219, 198)
            val foreground = Color.rgb(242, 247, 245)
            val muted = Color.rgb(184, 200, 196)
            val prefs = context.getSharedPreferences("mereview_browser", Context.MODE_PRIVATE)
            val density = context.resources.displayMetrics.density
            fun dp(v: Int) = (v * density + 0.5f).toInt()

            fun button(label: String): Button = Button(context).apply {
                text = label; isAllCaps = false; setTextColor(accent); textSize = 14f
                minWidth = dp(40); minimumWidth = dp(40); minHeight = dp(30)
                setPadding(dp(3), 0, dp(3), 0); setBackgroundColor(bar)
            }
            fun editField(hintText: String, single: Boolean = true): EditText = EditText(context).apply {
                hint = hintText; setSingleLine(single); textSize = 16f
                setTextColor(foreground); setHintTextColor(muted)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                setBackgroundColor(Color.rgb(38, 52, 49))
                showSoftInputOnFocus = false
            }
            // The car projection is a VirtualDisplay. The phone IME is not guaranteed to be
            // attachable to it, so text entry is rendered inside this display instead.
            var activeEdit: EditText? = null
            var webInputFocused = false
            var keyboardLanguage = "TH"
            var keyboardSymbols = false
            var keyboardSymbolsPage = 0
            var keyboardShift = false
            var keyboardCapsLock = false
            var keyboardPanel: LinearLayout? = null
            var webViewRef: WebView? = null

            fun showCarKeyboard(target: EditText? = null) {
                activeEdit = target
                webInputFocused = target == null
                keyboardPanel?.visibility = View.VISIBLE
                // Favorites editor is a sibling overlay above the browser content.
                // Keep the in-car keyboard as the topmost root overlay so it is visible
                // while editing either the favorite name or URL.
                keyboardPanel?.bringToFront()
                target?.let {
                    it.showSoftInputOnFocus = false
                    it.requestFocus()
                }
            }
            fun hideCarKeyboard() {
                keyboardPanel?.visibility = View.GONE
                activeEdit = null
                webInputFocused = false
            }
            fun insertKeyboardText(value: String) {
                val edit = activeEdit
                if (edit != null) {
                    val start = maxOf(0, edit.selectionStart)
                    val end = maxOf(start, edit.selectionEnd)
                    edit.text.replace(start, end, value)
                } else if (webInputFocused) {
                    val escaped = JSONObject.quote(value)
                    webViewRef?.evaluateJavascript("""(function(v){
                        var e=window.__mereviewKeyboardTarget;
                        if(!e||!e.isConnected)e=document.activeElement;
                        if(!e)return;
                        try{e.focus({preventScroll:true});}catch(_){e.focus();}
                        if(e.isContentEditable){document.execCommand('insertText',false,v);return;}
                        if(!('value' in e))return;
                        var proto=e.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;
                        var setter=Object.getOwnPropertyDescriptor(proto,'value')?.set;
                        var value=String(e.value||'');
                        var start=typeof e.selectionStart==='number'?e.selectionStart:value.length;
                        var end=typeof e.selectionEnd==='number'?e.selectionEnd:value.length;
                        var next=value.slice(0,start)+v+value.slice(end);
                        if(setter)setter.call(e,next);else e.value=next;
                        var caret=start+v.length;
                        try{e.setSelectionRange(caret,caret);}catch(_){}
                        var ev;
                        try{ev=new InputEvent('input',{bubbles:true,inputType:'insertText',data:v});}
                        catch(_){ev=new Event('input',{bubbles:true});}
                        e.dispatchEvent(ev);
                    })($escaped);""", null)
                }
            }
            fun shiftedKey(label: String): String {
                if (!(keyboardShift || keyboardCapsLock)) return label
                if (keyboardLanguage == "EN") return label.uppercase()
                val thaiShift = mapOf(
                    'ๅ' to '+', '/' to '๑', '-' to '๒', 'ภ' to '๓', 'ถ' to '๔',
                    'ุ' to 'ู', 'ึ' to '฿', 'ค' to '๕', 'ต' to '๖', 'จ' to '๗',
                    'ข' to '๘', 'ช' to '๙', 'ๆ' to '๐', 'ไ' to '"', 'ำ' to 'ฎ',
                    'พ' to 'ฑ', 'ะ' to 'ธ', 'ั' to 'ํ', 'ี' to '๊', 'ร' to 'ณ',
                    'น' to 'ฯ', 'ย' to 'ญ', 'บ' to 'ฐ', 'ล' to ',', 'ฟ' to 'ฤ',
                    'ห' to 'ฆ', 'ก' to 'ฏ', 'ด' to 'โ', 'เ' to 'ฌ', '้' to '็',
                    '่' to '๋', 'า' to 'ษ', 'ส' to 'ศ', 'ว' to 'ซ', 'ง' to '.',
                    'ผ' to '(', 'ป' to ')', 'แ' to 'ฉ', 'อ' to 'ฮ', 'ิ' to 'ฺ',
                    'ื' to '์', 'ท' to '?', 'ม' to 'ฒ', 'ใ' to 'ฬ', 'ฝ' to 'ฦ'
                )
                return label.map { thaiShift[it] ?: it }.joinToString("")
            }
            fun keyboardBackspace() {
                val edit = activeEdit
                if (edit != null) {
                    val start = maxOf(0, edit.selectionStart)
                    val end = maxOf(start, edit.selectionEnd)
                    if (start != end) edit.text.delete(start, end)
                    else if (start > 0) edit.text.delete(start - 1, start)
                } else if (webInputFocused) {
                    webViewRef?.evaluateJavascript("""(function(){
                        var e=window.__mereviewKeyboardTarget;
                        if(!e||!e.isConnected)e=document.activeElement;
                        if(!e)return;
                        try{e.focus({preventScroll:true});}catch(_){e.focus();}
                        if(e.isContentEditable){document.execCommand('delete');return;}
                        if(!('value' in e))return;
                        var proto=e.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;
                        var setter=Object.getOwnPropertyDescriptor(proto,'value')?.set;
                        var value=String(e.value||'');
                        var start=typeof e.selectionStart==='number'?e.selectionStart:value.length;
                        var end=typeof e.selectionEnd==='number'?e.selectionEnd:value.length;
                        if(start===end&&start>0)start--;
                        var next=value.slice(0,start)+value.slice(end);
                        if(setter)setter.call(e,next);else e.value=next;
                        try{e.setSelectionRange(start,start);}catch(_){}
                        var ev;
                        try{ev=new InputEvent('input',{bubbles:true,inputType:'deleteContentBackward',data:null});}
                        catch(_){ev=new Event('input',{bubbles:true});}
                        e.dispatchEvent(ev);
                    })();""", null)
                }
            }
            fun normalizeUrl(raw: String): String {
                val value = raw.trim()
                return when {
                    value.isEmpty() -> ""
                    value.startsWith("https://", true) || value.startsWith("http://", true) -> value
                    value.contains('.') && !value.contains(' ') -> "https://$value"
                    else -> "https://www.google.com/search?q=" + URLEncoder.encode(value, "UTF-8")
                }
            }
            fun readFavorites(): MutableList<MereviewFavorite> {
                val out = mutableListOf<MereviewFavorite>()
                val json = try { JSONArray(prefs.getString("favorites", "[]")) } catch (_: Exception) { JSONArray() }
                for (i in 0 until json.length()) {
                    val obj = json.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim(); val url = obj.optString("url").trim()
                    if (name.isNotEmpty() && url.isNotEmpty()) out.add(MereviewFavorite(name, url))
                }
                return out
            }
            fun writeFavorites(items: List<MereviewFavorite>) {
                val json = JSONArray()
                items.forEach { json.put(JSONObject().put("name", it.name).put("url", it.url)) }
                prefs.edit().putString("favorites", json.toString()).apply()
            }

            val root = FrameLayout(context).apply {
                setBackgroundColor(dark)
                isFocusable = true
                isFocusableInTouchMode = true
            }
            val main = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(dark) }
            root.addView(main, FrameLayout.LayoutParams(-1, -1))
            val toolbar = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(3), dp(4), dp(3)); setBackgroundColor(bar)
            }
            val back = button("‹"); val forward = button("›")
            val address = editField("ค้นหาหรือป้อนที่อยู่เว็บไซต์").apply {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
                imeOptions = EditorInfo.IME_ACTION_GO
            }
            val go = button("ไป"); val reload = button("↻"); val favorites = button("★"); val browserSettingsButton = button("⚙")
            toolbar.addView(back, LinearLayout.LayoutParams(dp(40), dp(46)))
            toolbar.addView(forward, LinearLayout.LayoutParams(dp(40), dp(46)))
            toolbar.addView(address, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
            toolbar.addView(go, LinearLayout.LayoutParams(dp(40), dp(46)))
            toolbar.addView(reload, LinearLayout.LayoutParams(dp(40), dp(46)))
            toolbar.addView(favorites, LinearLayout.LayoutParams(dp(44), dp(46)))
            toolbar.addView(browserSettingsButton, LinearLayout.LayoutParams(dp(44), dp(46)))
            main.addView(toolbar, LinearLayout.LayoutParams(-1, dp(52)))
            val status = TextView(context).apply {
                text = "${screenTitle.uppercase()}  •  พร้อมใช้งาน"; setTextColor(muted); textSize = 12f
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), 0)
                setBackgroundColor(Color.rgb(20, 32, 30))
            }
            main.addView(status, LinearLayout.LayoutParams(-1, dp(26)))
            if (dedicatedToolbar) {
                toolbar.visibility = View.GONE
                status.visibility = View.GONE
            }
            val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                isIndeterminate = true; visibility = View.GONE
                indeterminateTintList = android.content.res.ColorStateList.valueOf(accent)
            }
            main.addView(progress, LinearLayout.LayoutParams(-1, dp(3)))

            keyboardPanel = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(4), dp(3), dp(4), dp(3))
                setBackgroundColor(Color.rgb(18, 27, 39))
                visibility = View.GONE
            }
            fun keyButton(label: String, weight: Float = 1f, action: () -> Unit): Button =
                Button(context).apply {
                    text = label; isAllCaps = false; textSize = 14f
                    setTextColor(foreground); setBackgroundColor(Color.rgb(39, 53, 68))
                    minWidth = 0; minimumWidth = 0; minHeight = dp(38)
                    setPadding(dp(2), 0, dp(2), 0)
                    // Do not steal focus from the WebView's active HTML input when a car key is tapped.
                    isFocusable = false
                    isFocusableInTouchMode = false
                    setOnClickListener { action() }
                    tag = weight
                }
            fun backspaceKeyButton(label: String, weight: Float, action: () -> Unit): Button =
                keyButton(label, weight, action).apply {
                    val handler = Handler(Looper.getMainLooper())
                    var held = false
                    val repeat = object : Runnable {
                        override fun run() {
                            if (!held) return
                            action()
                            handler.postDelayed(this, 70L)
                        }
                    }
                    setOnTouchListener { _, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                held = true
                                action()
                                handler.postDelayed(repeat, ViewConfiguration.getLongPressTimeout().toLong())
                                true
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                                held = false
                                handler.removeCallbacks(repeat)
                                true
                            }
                            else -> true
                        }
                    }
                    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(v: View) {}
                        override fun onViewDetachedFromWindow(v: View) {
                            held = false
                            handler.removeCallbacks(repeat)
                        }
                    })
                }
            // Callback is declared before addKeyRow because the keyboard row builder
            // needs to refresh the keyboard after a one-shot Shift key is consumed.
            var renderKeyboard: (() -> Unit)? = null
            fun addKeyRow(labels: List<String>, shiftedLabels: List<String> = labels) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                labels.forEachIndexed { index, label ->
                    val shown = if (keyboardShift || keyboardCapsLock) shiftedLabels.getOrElse(index) { label } else label
                    val b = keyButton(shown) {
                        insertKeyboardText(shown)
                        if (keyboardShift) {
                            keyboardShift = false
                            renderKeyboard?.invoke()
                        }
                    }
                    row.addView(b, LinearLayout.LayoutParams(0, dp(26), 1f).apply {
                        setMargins(dp(1), dp(2), dp(1), dp(2))
                    })
                }
                keyboardPanel?.addView(row, LinearLayout.LayoutParams(-1, dp(34)))
            }
            renderKeyboard = keyboardRender@{
                val panel = keyboardPanel ?: return@keyboardRender
                panel.removeAllViews()
                val header = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                header.addView(TextView(context).apply {
                    text = if (keyboardLanguage == "TH") "แป้นพิมพ์ไทย" else "English keyboard"
                    setTextColor(accent); textSize = 13f
                }, LinearLayout.LayoutParams(0, dp(30), 1f))
                header.addView(keyButton(if (keyboardLanguage == "TH") "TH ✓ / EN" else "TH / EN ✓") {
                    keyboardLanguage = if (keyboardLanguage == "TH") "EN" else "TH"
                    keyboardSymbols = false; keyboardShift = false; renderKeyboard?.invoke()
                }, LinearLayout.LayoutParams(dp(88), dp(28)))
                header.addView(keyButton("ปิด") { hideCarKeyboard() }, LinearLayout.LayoutParams(dp(46), dp(28)))
                panel.addView(header)

                if (keyboardSymbols) {
                    val symbolPages = listOf(
                        listOf("1 2 3 4 5 6 7 8 9 0".split(" "), "! @ # $ % & * ( )".split(" "), "- _ = + [ ] { }".split(" "), listOf(";", ":", "'", "\"", ",", ".", "/", "?", "\\")),
                        listOf("฿ € £ ¥ § © ® ™ ° •".split(" "), "` ~ ^ | < > _ = +".split(" "), "ฯ ฿ ๏ ๚ ๛ ฯ ๆ ฯ".split(" ")),
                        listOf("ฃ ฅ ฤ ฦ ฯ ๆ ๚ ๛".split(" "), "ะ า ิ ี ึ ื ุ ู เ แ โ ใ ไ".split(" "), "่ ้ ๊ ๋ ์ ํ ๎ ั ำ ๐ ๑ ๒ ๓ ๔ ๕ ๖ ๗ ๘ ๙".split(" "))
                    )
                    val page = symbolPages[keyboardSymbolsPage.coerceIn(0, symbolPages.lastIndex)]
                    page.forEach { addKeyRow(it) }
                } else if (keyboardLanguage == "TH") {
                    // Thai Kedmanee layout: all 44 consonants, vowels, tone marks,
                    // and the standard shifted symbols remain available on the main key rows.
                    val thaiRows = listOf(
                        "ๅ/-ภถุึคตจขช",
                        "ๆไำพะัีรนยบล",
                        "ฟหกดเ้่าสวง",
                        "ผปแอิืทมใฝ"
                    )
                    val thaiShiftRows = listOf(
                        "+๑๒๓๔ู฿๕๖๗๘๙",
                        "๐\"ฎฑธํ๊ณฯญฐ,",
                        "ฤฆฏโฌ็๋ษศซ.",
                        "()ฉฮฺ์?ฒฬฦ"
                    )
                    thaiRows.forEachIndexed { index, row ->
                        addKeyRow(
                            row.map { it.toString() },
                            thaiShiftRows[index].map { it.toString() }
                        )
                    }
                } else {
                    addKeyRow("qwertyuiop".map { it.toString() }, "QWERTYUIOP".map { it.toString() })
                    addKeyRow("asdfghjkl".map { it.toString() }, "ASDFGHJKL".map { it.toString() })
                    addKeyRow("zxcvbnm".map { it.toString() }, "ZXCVBNM".map { it.toString() })
                }

                val bottom = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                fun bottomKey(label: String, w: Float, action: () -> Unit) {
                    bottom.addView(keyButton(label, w, action), LinearLayout.LayoutParams(0, dp(30), w).apply {
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    })
                }
                bottomKey(if (keyboardSymbols) "ABC" else "?123", 1.1f) {
                    keyboardSymbols = !keyboardSymbols; keyboardSymbolsPage = 0; keyboardShift = false; renderKeyboard?.invoke()
                }
                if (keyboardSymbols) {
                    bottomKey("หน้า ${keyboardSymbolsPage + 1}/3", 1.0f) {
                        keyboardSymbolsPage = (keyboardSymbolsPage + 1) % 3; renderKeyboard?.invoke()
                    }
                } else {
                    bottomKey(if (keyboardShift) "⇧ Shift" else "⇧ Shift", 0.95f) {
                        keyboardShift = !keyboardShift; renderKeyboard?.invoke()
                    }
                    bottomKey(if (keyboardCapsLock) "Caps ✓" else "Caps", 0.95f) {
                        keyboardCapsLock = !keyboardCapsLock; renderKeyboard?.invoke()
                    }
                }
                bottomKey("เว้นวรรค", 3.2f) { insertKeyboardText(" ") }
                bottom.addView(backspaceKeyButton("ลบ ⌫", 1.1f) { keyboardBackspace() },
                    LinearLayout.LayoutParams(0, dp(38), 1.1f).apply {
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    })
                bottomKey("Enter ↵", 1.0f) {
                    val edit = activeEdit
                    if (edit === address) {
                        webViewRef?.loadUrl(normalizeUrl(address.text.toString()))
                        hideCarKeyboard()
                    } else if (edit != null) edit.clearFocus()
                    else if (webInputFocused) webViewRef?.evaluateJavascript("(function(){var e=document.activeElement;if(e&&e.form)e.form.requestSubmit();else if(e)e.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',bubbles:true}));})();", null)
                    hideCarKeyboard()
                }
                panel.addView(bottom, LinearLayout.LayoutParams(-1, dp(34)))
            }
            renderKeyboard?.invoke()
            // Attach keyboard to the root FrameLayout, not the browser's main column.
            // This allows it to appear above the Favorites add/edit panels as well.
            (keyboardPanel!!.parent as? ViewGroup)?.removeView(keyboardPanel)
            root.addView(
                keyboardPanel!!,
                FrameLayout.LayoutParams(-1, dp(208), Gravity.BOTTOM)
            )
            keyboardPanel?.bringToFront()

            val web = object : WebView(context) {
                // HTML fields are edited by the in-car keyboard. Do not route Android's
                // physical-phone IME to the phone display for this VirtualDisplay browser.
                override fun onCheckIsTextEditor(): Boolean = false
                override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? = null
            }.apply {
                setBackgroundColor(Color.WHITE)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.allowFileAccess = true
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                // Google Maps and some streaming sites reject the Android WebView marker.
                // Keep the device's real Chromium version while presenting a regular Chrome UA.
                settings.userAgentString = settings.userAgentString
                    .replace("; wv", "")
                    .replace("Version/4.0 ", "")
                settings.loadsImagesAutomatically = true
                android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(false)
                settings.setGeolocationEnabled(allowGeolocation)
            }
            webViewRef = web
            val mobileUserAgent = web.settings.userAgentString
            fun applyBrowserProfile(reloadPage: Boolean = true) {
                val desktop = prefs.getBoolean("desktop_mode", false)
                val ua = if (desktop) mobileUserAgent
                    .replace(Regex("\\(Linux; Android [^)]+\\)"), "(X11; Linux x86_64)")
                    .replace(" Mobile Safari/", " Safari/")
                    else mobileUserAgent
                web.settings.userAgentString = ua
                web.settings.useWideViewPort = desktop
                web.settings.loadWithOverviewMode = true
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    web.settings.forceDark = when (prefs.getInt("force_dark_mode", 0)) {
                        1 -> android.webkit.WebSettings.FORCE_DARK_ON
                        2 -> android.webkit.WebSettings.FORCE_DARK_AUTO
                        else -> android.webkit.WebSettings.FORCE_DARK_OFF
                    }
                }
                if (reloadPage) web.reload()
            }
            web.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    onTouchActivity?.invoke()
                }
                false
            }
            web.addJavascriptInterface(object {
                @JavascriptInterface fun onCarInputFocus() {
                    root.post { showCarKeyboard(null) }
                }
                @JavascriptInterface fun onCarInputBlur() {
                    root.post { if (webInputFocused) hideCarKeyboard() }
                }
            }, "MereviewCarInput")
            main.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))

            // HTML5 video full-screen surface supplied by YouTube/WebChromeClient.
            val fullScreenLayer = FrameLayout(context).apply {
                setBackgroundColor(Color.BLACK); visibility = View.GONE
                isFocusable = true; isFocusableInTouchMode = true
            }
            root.addView(fullScreenLayer, FrameLayout.LayoutParams(-1, -1))
            var customView: View? = null
            var customViewCallback: WebChromeClient.CustomViewCallback? = null

            // Favorites are native in-layout panels, not window dialogs; this works in the car surface too.
            val favoritesPanel = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8))
                setBackgroundColor(Color.rgb(22, 32, 30)); visibility = View.GONE
            }
            root.addView(favoritesPanel, FrameLayout.LayoutParams(-1, -1))
            val editorPanel = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(12), dp(18), dp(12))
                setBackgroundColor(Color.rgb(22, 32, 30)); visibility = View.GONE
            }
            root.addView(editorPanel, FrameLayout.LayoutParams(-1, -1))
            val deleteConfirmPanel = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(dp(18), dp(12), dp(18), dp(12)); setBackgroundColor(Color.rgb(22, 32, 30)); visibility = View.GONE
            }
            root.addView(deleteConfirmPanel, FrameLayout.LayoutParams(-1, -1))
            val browserSettingsPanel = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(12), dp(18), dp(12))
                setBackgroundColor(Color.rgb(22, 32, 30)); visibility = View.GONE
            }
            root.addView(browserSettingsPanel, FrameLayout.LayoutParams(-1, -1))

            fun title(text: String) = TextView(context).apply {
                this.text = text; textSize = 19f; setTextColor(foreground)
                setPadding(dp(8), dp(8), dp(8), dp(12))
            }
            fun hidePanels() {
                favoritesPanel.visibility = View.GONE; editorPanel.visibility = View.GONE
                deleteConfirmPanel.visibility = View.GONE; browserSettingsPanel.visibility = View.GONE
            }
            fun renderBrowserSettings() {
                browserSettingsPanel.removeAllViews()
                browserSettingsPanel.addView(title("ตั้งค่า Mereview Browser"))
                val desktop = prefs.getBoolean("desktop_mode", false)
                val darkMode = prefs.getInt("force_dark_mode", 0)
                val darkLabel = when (darkMode) { 1 -> "เปิด"; 2 -> "อัตโนมัติ"; else -> "ปิด" }
                val desktopToggle = button("เวอร์ชันเดสก์ท็อป: ${if (desktop) "เปิด" else "ปิด"}")
                val darkToggle = button("โหมดมืด: $darkLabel")
                val zoomIn = button("ซูมเข้า  +")
                val zoomOut = button("ซูมออก  −")
                val videoQualityMenu = button("เปิดเมนูคุณภาพวิดีโอของเว็บไซต์")
                val scaleContain = button("วิดีโอ: พอดีจอ")
                val scaleCover = button("วิดีโอ: เต็มจอ")
                val scaleOriginal = button("วิดีโอ: ขนาดต้นฉบับ")
                val closeSettings = button("ปิด")
                listOf(desktopToggle, darkToggle, zoomIn, zoomOut, videoQualityMenu, scaleContain, scaleCover, scaleOriginal, closeSettings).forEach {
                    browserSettingsPanel.addView(it, LinearLayout.LayoutParams(-1, dp(48)))
                }
                desktopToggle.setOnClickListener {
                    prefs.edit().putBoolean("desktop_mode", !prefs.getBoolean("desktop_mode", false)).apply()
                    applyBrowserProfile(); renderBrowserSettings()
                }
                darkToggle.setOnClickListener {
                    prefs.edit().putInt("force_dark_mode", (prefs.getInt("force_dark_mode", 0) + 1) % 3).apply()
                    applyBrowserProfile(); renderBrowserSettings()
                }
                zoomIn.setOnClickListener { web.zoomIn() }
                zoomOut.setOnClickListener { web.zoomOut() }
                videoQualityMenu.setOnClickListener {
                    val discover = """(function(){
                        var found=[];
                        function add(kind,player,levels,current){
                            if(!levels||!levels.length)return;
                            var rows=[];
                            for(var i=0;i<levels.length;i++){
                                var x=levels[i],label="";
                                if(typeof x==="string")label=x;
                                else label=(x.height?x.height+"p ":"")+(x.width&&x.height?x.width+"×"+x.height+" ":"")+(x.bitrate?Math.round(x.bitrate/1000)+" kbps ":"")+(x.label||x.id||"");
                                if(!label.trim())label="ตัวเลือก "+(i+1);
                                rows.push({index:i,label:label.trim(),selected:i===current});
                            }
                            found.push({kind:kind,player:player,levels:rows});
                        }
                        var yt=document.getElementById("movie_player");
                        try{if(yt&&yt.getAvailableQualityLevels){var q=yt.getAvailableQualityLevels(),cur=q.indexOf(yt.getPlaybackQuality());add("youtube",0,q,cur);}}catch(e){}
                        var videos=[].slice.call(document.querySelectorAll("video"));
                        videos.forEach(function(v,vi){
                            var h=v.hls||v._hls||v.__hls||window.hls;
                            try{if(h&&h.levels)add("hls",vi,h.levels,h.currentLevel);}catch(e){}
                            var d=v._dashjs_player||v.dashPlayer||window.dashPlayer||window.player;
                            try{if(d&&d.getBitrateInfoListFor){var b=d.getBitrateInfoListFor("video");add("dash",vi,b,d.getQualityFor("video"));}}catch(e){}
                            var s=v.__shakaPlayer||v.shakaPlayer||v.ui&&v.ui.getControls&&v.ui.getControls().getPlayer()||window.shakaPlayer||window.player;
                            try{if(s&&s.getVariantTracks){var t=s.getVariantTracks().filter(function(x){return x.type==="variant"||x.videoId!=null;});add("shaka",vi,t,t.findIndex(function(x){return x.active;}));}}catch(e){}
                        });
                        try{if(typeof window.jwplayer==="function"){var jw=window.jwplayer();if(jw&&jw.getQualityLevels)add("jw",0,jw.getQualityLevels(),jw.getCurrentQuality());}}catch(e){}
                        try{if(window.videojs&&window.videojs.getAllPlayers){window.videojs.getAllPlayers().forEach(function(p,i){var q=p.qualityLevels&&p.qualityLevels();if(q&&q.length){var a=[];for(var n=0;n<q.length;n++)a.push({height:q[n].height,bitrate:q[n].bitrate,label:q[n].label});add("videojs",i,a,q.selectedIndex);}});}}catch(e){}
                        window.__mereviewVideoQualitySet=function(kind,player,index){
                            try{
                                if(kind==="youtube"){var p=document.getElementById("movie_player"),q=p.getAvailableQualityLevels()[index];if(q){p.setPlaybackQualityRange(q);p.setPlaybackQuality(q);}return;}
                                if(kind==="hls"){var v=videos[player],h=v&&(v.hls||v._hls||v.__hls||window.hls);if(h){h.currentLevel=index;h.nextLevel=index;}return;}
                                if(kind==="dash"){var v=videos[player],d=v&&(v._dashjs_player||v.dashPlayer)||window.dashPlayer||window.player;if(d&&d.setQualityFor)d.setQualityFor("video",index);return;}
                                if(kind==="shaka"){var v=videos[player],s=v&&(v.__shakaPlayer||v.shakaPlayer||v.ui&&v.ui.getControls&&v.ui.getControls().getPlayer())||window.shakaPlayer||window.player;if(s&&s.selectVariantTrack){var t=s.getVariantTracks().filter(function(x){return x.type==="variant"||x.videoId!=null;});if(t[index])s.selectVariantTrack(t[index],true);}return;}
                                if(kind==="jw"){var jw=window.jwplayer();if(jw&&jw.setCurrentQuality)jw.setCurrentQuality(index);return;}
                                if(kind==="videojs"){var p=window.videojs.getAllPlayers()[player],q=p&&p.qualityLevels&&p.qualityLevels();if(q)for(var i=0;i<q.length;i++)q[i].enabled=(i===index);}
                            }catch(e){console.error("Mereview quality switch",e);}
                        };
                        return JSON.stringify(found);
                    })()"""
                    web.evaluateJavascript(discover) { raw ->
                        val decoded = runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull()
                        val players = runCatching { JSONArray(decoded ?: "[]") }.getOrElse { JSONArray() }
                        root.post {
                            browserSettingsPanel.removeAllViews()
                            browserSettingsPanel.addView(title("เลือกคุณภาพวิดีโอ"))
                            if (players.length() == 0) {
                                status.text = "ใช้เมนูคุณภาพของเครื่องเล่นเว็บไซต์"
                                web.evaluateJavascript("""(function(){
                                    var v=document.querySelector("video");
                                    if(v){v.controls=true;try{v.dispatchEvent(new MouseEvent("mousemove",{bubbles:true,clientX:Math.round(innerWidth/2),clientY:Math.round(innerHeight/2)}));}catch(e){}}
                                    var host=location.hostname.toLowerCase();
                                    var isIqiyi=/(^|\.)iq\.com$/.test(host)||/(^|\.)iqiyi\.com$/.test(host);
                                    var hit=null;
                                    if(isIqiyi){
                                        var player=document.querySelector(".XPlayer_root__eWzab,[class*='XPlayer_root'],.iqp-player[data-player-hook='container'],#areaLeftContainer,#outlayer");
                                        if(player){
                                            var pr=player.getBoundingClientRect();
                                            var qualitySelectors=[
                                                "[data-ai-entity*='画质']","[data-ai-entity*='清晰度']","[data-ai-entity*='分辨率']",
                                                "[data-xplayer-control-key*='quality' i]","[data-xplayer-control-key*='definition' i]",
                                                "[class*='quality' i]","[class*='definition' i]","[class*='resolution' i]",
                                                "[aria-label*='画质']","[aria-label*='清晰度']","[title*='画质']","[title*='清晰度']"
                                            ];
                                            for(var qi=0;qi<qualitySelectors.length&&!hit;qi++){
                                                var matches=player.querySelectorAll(qualitySelectors[qi]);
                                                for(var qj=0;qj<matches.length;qj++){
                                                    var qe=matches[qj],qr=qe.getBoundingClientRect();
                                                    if(qr.width>0&&qr.height>0&&qr.bottom>=pr.bottom-pr.height*.42){hit=qe;break;}
                                                }
                                            }
                                            if(!hit){
                                                var nodes=player.querySelectorAll("button,[role='button'],[data-ai-entity],[data-xplayer-control-key],div,span");
                                                var best=null,bestScore=-1;
                                                for(var ni=0;ni<nodes.length;ni++){
                                                    var e=nodes[ni],r=e.getBoundingClientRect();
                                                    if(!r.width||!r.height||r.bottom<pr.bottom-pr.height*.42)continue;
                                                    var label=[e.getAttribute("aria-label"),e.getAttribute("title"),e.getAttribute("data-ai-entity"),e.getAttribute("data-xplayer-control-key"),e.innerText,e.textContent].join(" ").replace(/\s+/g," ").trim();
                                                    if(label.length>32||!/(画质|清晰度|分辨率|quality|definition|(?:auto|自动|(?:240|360|480|720|1080|1440|2160)\s*p))/i.test(label))continue;
                                                    var score=0;
                                                    if(/画质|清晰度|分辨率|quality|definition/i.test(label))score+=100;
                                                    if(/^(auto|自动|(?:240|360|480|720|1080|1440|2160)\s*p)$/i.test(label))score+=30;
                                                    if(r.width<pr.width*.35)score+=10;
                                                    if(score>bestScore){best=e;bestScore=score;}
                                                }
                                                hit=best;
                                            }
                                        }
                                    }
                                    if(!hit){
                                        var selectors=[".ytp-settings-button",".jw-icon-settings",".vjs-settings-button",".dplayer-setting",".xgplayer-setting",".txp_btn_setting",".iqp-btn-setting",".iqp-btn-quality",".iqp-btn-definition","[data-uia*='settings']","[data-testid*='settings']","button[aria-label*='setting' i]","[role=button][aria-label*='setting' i]","[aria-label*='画质']","[aria-label*='清晰度']","[title*='画质']","[title*='清晰度']"];
                                        for(var i=0;i<selectors.length&&!hit;i++){var e=document.querySelector(selectors[i]);if(e){var r=e.getBoundingClientRect();if(r.width>0&&r.height>0)hit=e;}}
                                    }
                                    if(!hit){
                                        var nodes=[].slice.call(document.querySelectorAll("button,[role=button],[aria-label],[title]"));
                                        hit=nodes.find(function(e){var r=e.getBoundingClientRect();var s=[e.getAttribute("aria-label"),e.getAttribute("title"),e.innerText,e.textContent].join(" ");return r.width>0&&r.height>0&&/(settings|setting|quality|resolution|画质|清晰度|分辨率|คุณภาพ|ตั้งค่า|设置|設定)/i.test(s);});
                                    }
                                    if(hit){hit.click();}
                                })()""", null)
                                browserSettingsPanel.visibility = View.GONE
                                main.visibility = View.VISIBLE
                            } else {
                                for (pIndex in 0 until players.length()) {
                                    val player = players.optJSONObject(pIndex) ?: continue
                                    val kind = player.optString("kind")
                                    val playerIndex = player.optInt("player", 0)
                                    val levels = player.optJSONArray("levels") ?: JSONArray()
                                    for (levelIndex in 0 until levels.length()) {
                                        val level = levels.optJSONObject(levelIndex) ?: continue
                                        val label = level.optString("label", "ตัวเลือก " + (levelIndex + 1))
                                        val option = button(label + if (level.optBoolean("selected")) "  ✓" else "")
                                        option.setOnClickListener {
                                            val kindArg = JSONObject.quote(kind)
                                            web.evaluateJavascript("window.__mereviewVideoQualitySet($kindArg,$playerIndex,$levelIndex)", null)
                                            status.text = "สั่งเปลี่ยนคุณภาพวิดีโอเป็น $label"
                                            browserSettingsPanel.visibility = View.GONE
                                            main.visibility = View.VISIBLE
                                        }
                                        browserSettingsPanel.addView(option, LinearLayout.LayoutParams(-1, dp(44)))
                                    }
                                }
                                val closeQuality = button("ปิด")
                                closeQuality.setOnClickListener { browserSettingsPanel.visibility = View.GONE; main.visibility = View.VISIBLE }
                                browserSettingsPanel.addView(closeQuality, LinearLayout.LayoutParams(-1, dp(48)))
                                main.visibility = View.GONE
                                browserSettingsPanel.visibility = View.VISIBLE
                            }
                        }
                    }
                }
                fun setVideoScale(value: String, label: String) {
                    prefs.edit().putString("video_scale", value).apply()
                    val fit = JSONObject.quote(value)
                    web.evaluateJavascript("""(function(f){
                        function apply(){document.querySelectorAll("video").forEach(function(v){v.style.objectFit=f;v.style.width="100%";v.style.height="100%";});}
                        apply();if(!window.__mereviewVideoScaleObserver){window.__mereviewVideoScaleObserver=new MutationObserver(apply);window.__mereviewVideoScaleObserver.observe(document.documentElement,{childList:true,subtree:true});}
                    })($fit)""", null)
                    status.text = "ปรับการแสดงผลวิดีโอ: $label"
                }
                scaleContain.setOnClickListener { setVideoScale("contain", "พอดีจอ") }
                scaleCover.setOnClickListener { setVideoScale("cover", "เต็มจอ") }
                scaleOriginal.setOnClickListener { setVideoScale("initial", "ขนาดต้นฉบับ") }
                closeSettings.setOnClickListener { browserSettingsPanel.visibility = View.GONE; main.visibility = View.VISIBLE }
                browserSettingsPanel.visibility = View.VISIBLE
            }
            lateinit var renderFavorites: () -> Unit
            lateinit var showEditor: (MereviewFavorite?, Int) -> Unit
            renderFavorites = {
                favoritesPanel.removeAllViews()
                val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                header.addView(title("รายการโปรด"), LinearLayout.LayoutParams(0, -2, 1f))
                val add = button("＋ เพิ่ม"); val close = button("ปิด")
                header.addView(add); header.addView(close)
                favoritesPanel.addView(header)
                val scroll = ScrollView(context)
                val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                val items = readFavorites()
                if (items.isEmpty()) rows.addView(title("ยังไม่มีรายการโปรด กด + เพิ่ม เพื่อบันทึกเว็บไซต์"))
                items.forEachIndexed { index, item ->
                    val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    val open = button(item.name).apply { setOnClickListener {
                        hidePanels(); main.visibility = View.VISIBLE; web.loadUrl(item.url)
                    } }
                    val edit = button("แก้ไข").apply { setOnClickListener { showEditor(item, index) } }
                    val delete = button("ลบ").apply { setOnClickListener {
                        favoritesPanel.visibility = View.GONE; deleteConfirmPanel.removeAllViews()
                        deleteConfirmPanel.addView(title("ต้องการลบ ‘${item.name}’ หรือไม่?"))
                        val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                        actions.addView(button("ยกเลิก").apply { setOnClickListener { deleteConfirmPanel.visibility = View.GONE; favoritesPanel.visibility = View.VISIBLE } })
                        actions.addView(button("ยืนยันลบ").apply { setOnClickListener {
                            val updated = readFavorites(); val match = updated.indexOfFirst { it.name == item.name && it.url == item.url }
                            if (match >= 0) updated.removeAt(match)
                            writeFavorites(updated); deleteConfirmPanel.visibility = View.GONE; favoritesPanel.visibility = View.VISIBLE; renderFavorites()
                        } })
                        deleteConfirmPanel.addView(actions); deleteConfirmPanel.visibility = View.VISIBLE
                    } }
                    row.addView(open, LinearLayout.LayoutParams(0, dp(50), 1f)); row.addView(edit); row.addView(delete)
                    rows.addView(row)
                }
                scroll.addView(rows); favoritesPanel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
                add.setOnClickListener { showEditor(null, -1) }
                close.setOnClickListener { favoritesPanel.visibility = View.GONE; main.visibility = View.VISIBLE }
            }
            showEditor = { existing, index ->
                favoritesPanel.visibility = View.GONE; editorPanel.removeAllViews()
                editorPanel.addView(title(if (existing == null) "เพิ่มรายการโปรด" else "แก้ไขรายการโปรด"))
                val nameInput = editField("ตั้งชื่อรายการ", false).apply { setText(existing?.name ?: web.title.orEmpty()) }
                val urlInput = editField("URL เว็บไซต์").apply {
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
                    setText(existing?.url ?: web.url.orEmpty())
                }
                editorPanel.addView(nameInput, LinearLayout.LayoutParams(-1, dp(54)))
                editorPanel.addView(urlInput, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(8) })
                nameInput.setOnClickListener {
                    nameInput.requestFocus()
                    nameInput.setSelection(nameInput.text?.length ?: 0)
                    showCarKeyboard(nameInput)
                }
                nameInput.setOnFocusChangeListener { _, focused ->
                    if (focused && editorPanel.visibility == View.VISIBLE) showCarKeyboard(nameInput)
                }
                urlInput.setOnClickListener {
                    urlInput.requestFocus()
                    urlInput.setSelection(urlInput.text?.length ?: 0)
                    showCarKeyboard(urlInput)
                }
                urlInput.setOnFocusChangeListener { _, focused ->
                    if (focused && editorPanel.visibility == View.VISIBLE) showCarKeyboard(urlInput)
                }
                val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
                actions.addView(button("ยกเลิก").apply { setOnClickListener { editorPanel.visibility = View.GONE; favoritesPanel.visibility = View.VISIBLE; renderFavorites() } })
                actions.addView(button("บันทึก").apply { setOnClickListener {
                    val name = nameInput.text.toString().trim(); val url = normalizeUrl(urlInput.text.toString())
                    if (name.isEmpty() || url.isEmpty()) { status.text = "กรุณากรอกชื่อและ URL"; return@setOnClickListener }
                    val items = readFavorites(); val item = MereviewFavorite(name, url)
                    if (index in items.indices) items[index] = item else items.add(item)
                    writeFavorites(items); editorPanel.visibility = View.GONE; favoritesPanel.visibility = View.VISIBLE; renderFavorites()
                    status.text = "บันทึกรายการโปรดแล้ว: $name"
                    hideCarKeyboard()
                } })
                editorPanel.addView(actions)
                editorPanel.visibility = View.VISIBLE
                showCarKeyboard(nameInput)
            }

            web.webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
                    if (request == null) return
                    val host = request.origin.host?.lowercase().orEmpty()
                    val trustedStreamingOrigin = listOf(
                        "wetv.vip", "netflix.com", "disneyplus.com", "iq.com"
                    ).any { host == it || host.endsWith(".$it") }
                    // EME protected-media permission is distinct from camera/microphone.
                    // Grant only this named capability to the four first-party streaming sites.
                    val protectedMedia = request.resources.filter {
                        it == android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                    }.toTypedArray()
                    if (trustedStreamingOrigin && protectedMedia.isNotEmpty()) {
                        request.grant(protectedMedia)
                    } else {
                        request.deny()
                    }
                }
                override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: android.webkit.GeolocationPermissions.Callback?) {
                    val parsedOrigin = runCatching { android.net.Uri.parse(origin) }.getOrNull()
                    val host = parsedOrigin?.host?.lowercase()
                    val trustedMapOrigin = allowGeolocation &&
                        parsedOrigin?.scheme == "https" &&
                        (host == "openstreetmap.org" || host?.endsWith(".openstreetmap.org") == true || host == "google.com" || host?.endsWith(".google.com") == true)
                    val locationGranted =
                        context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    callback?.invoke(origin, trustedMapOrigin && locationGranted, false)
                }
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress.progress = newProgress
                    progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }
                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) status.text = "${screenTitle.uppercase()}  •  $title"
                }
                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) return
                    if (customView != null) { callback?.onCustomViewHidden(); return }
                    customView = view; customViewCallback = callback
                    main.visibility = View.GONE; hidePanels()
                    fullScreenLayer.removeAllViews()
                    fullScreenLayer.addView(view, FrameLayout.LayoutParams(-1, -1))
                    fullScreenLayer.visibility = View.VISIBLE
                    fullScreenLayer.requestFocus()
                }
                override fun onHideCustomView() {
                    fullScreenLayer.removeAllViews(); fullScreenLayer.visibility = View.GONE
                    customView = null; customViewCallback = null; main.visibility = View.VISIBLE
                }
            }
            web.webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    progress.visibility = View.VISIBLE; status.text = "${screenTitle.uppercase()}  •  กำลังโหลดเว็บไซต์…"
                    if (!url.isNullOrBlank()) address.setText(url)
                }
                override fun onPageFinished(view: WebView?, url: String?) {
                    progress.visibility = View.GONE
                    if (!url.isNullOrBlank()) {
                        prefs.edit().putString("last_url", url).apply()
                        if (address.text.toString() != url) address.setText(url)
                    }
                    val savedScale = JSONObject.quote(prefs.getString("video_scale", "contain") ?: "contain")
                    view?.evaluateJavascript("""(function(f){
                        function apply(){document.querySelectorAll("video").forEach(function(v){v.style.objectFit=f;});}
                        apply();if(!window.__mereviewVideoScaleObserver){window.__mereviewVideoScaleObserver=new MutationObserver(apply);window.__mereviewVideoScaleObserver.observe(document.documentElement,{childList:true,subtree:true});}
                    })($savedScale)""", null)
                    back.isEnabled = view?.canGoBack() == true; forward.isEnabled = view?.canGoForward() == true
                    view?.evaluateJavascript("""(function(){if(window.__mereviewKeyboardBound)return;window.__mereviewKeyboardBound=true;document.addEventListener('focusin',function(e){var t=e.target;if(t&&(t.tagName==='INPUT'||t.tagName==='TEXTAREA'||t.isContentEditable)){window.__mereviewKeyboardTarget=t;if(window.MereviewCarInput)MereviewCarInput.onCarInputFocus();}});document.addEventListener('focusout',function(e){var leaving=e.target;setTimeout(function(){var t=document.activeElement;if(t&&(t.tagName==='INPUT'||t.tagName==='TEXTAREA'||t.isContentEditable)){window.__mereviewKeyboardTarget=t;return;}if(window.__mereviewKeyboardTarget===leaving){if(window.MereviewCarInput)MereviewCarInput.onCarInputBlur();}},120);});})();""", null)
                }
                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) {
                        progress.visibility = View.GONE
                        status.text = "โหลดไม่สำเร็จ: ${error?.description ?: "ตรวจสอบอินเทอร์เน็ต"}"
                    }
                }
                override fun onReceivedHttpError(
                    view: WebView?, request: WebResourceRequest?, response: android.webkit.WebResourceResponse?
                ) {
                    if (request?.isForMainFrame == true && response != null) {
                        status.text = "เว็บไซต์ตอบกลับ HTTP ${response.statusCode}: ${response.reasonPhrase ?: "ไม่ทราบสาเหตุ"}"
                    }
                }
            }

            fun navigate(raw: String) {
                val target = normalizeUrl(raw)
                if (target.isNotEmpty()) { hideCarKeyboard(); hidePanels(); main.visibility = View.VISIBLE; web.loadUrl(target) }
            }
            back.setOnClickListener { if (web.canGoBack()) web.goBack() }
            forward.setOnClickListener { if (web.canGoForward()) web.goForward() }
            go.setOnClickListener { navigate(address.text.toString()) }
            reload.setOnClickListener { web.reload() }
            address.setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_ACTION_DONE) {
                    navigate(address.text.toString())
                    hideCarKeyboard(); true
                } else false
            }
            address.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) showCarKeyboard(address) }
            address.setOnClickListener { showCarKeyboard(address) }
            favorites.setOnClickListener {
                hidePanels(); main.visibility = View.GONE
                favoritesPanel.visibility = View.VISIBLE; renderFavorites()
            }
            browserSettingsButton.setOnClickListener {
                hidePanels(); main.visibility = View.GONE; renderBrowserSettings()
            }

            backHandlerRef[0] = {
                when {
                    customView != null -> {
                        customViewCallback?.onCustomViewHidden()
                        fullScreenLayer.removeAllViews(); fullScreenLayer.visibility = View.GONE
                        customView = null; customViewCallback = null; main.visibility = View.VISIBLE
                        true
                    }
                    editorPanel.visibility == View.VISIBLE -> { editorPanel.visibility = View.GONE; favoritesPanel.visibility = View.VISIBLE; renderFavorites(); true }
                    deleteConfirmPanel.visibility == View.VISIBLE -> { deleteConfirmPanel.visibility = View.GONE; favoritesPanel.visibility = View.VISIBLE; true }
                    favoritesPanel.visibility == View.VISIBLE -> { favoritesPanel.visibility = View.GONE; main.visibility = View.VISIBLE; true }
                    browserSettingsPanel.visibility == View.VISIBLE -> { browserSettingsPanel.visibility = View.GONE; main.visibility = View.VISIBLE; true }
                    web.canGoBack() -> { web.goBack(); true }
                    else -> false
                }
            }
            webRef[0] = web
            applyBrowserProfile(reloadPage = false)
            val startUrl = prefs.getString("last_url", initialUrl)?.takeIf { it.isNotBlank() } ?: initialUrl
            address.setText(startUrl)
            web.loadUrl(startUrl)
            root
        },
        update = { }
    )

    DisposableEffect(runtime) {
        val handler: () -> Boolean = { backHandlerRef[0]?.invoke() ?: false }
        runtime.screenBack = handler
        onDispose {
            if (runtime.screenBack === handler) runtime.screenBack = null
            backHandlerRef[0] = null
            webRef[0]?.apply {
                stopLoading(); webChromeClient = null; webViewClient = WebViewClient(); destroy()
            }
            webRef[0] = null
        }
    }
}
