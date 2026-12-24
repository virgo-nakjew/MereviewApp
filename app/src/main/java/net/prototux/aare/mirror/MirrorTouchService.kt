package net.prototux.aare.mirror

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.graphics.Path
import android.os.SystemClock
import android.os.Build
import android.view.Display
import net.prototux.aare.host.HostedAppDisplayController
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Replays touch input from the car screen onto the phone screen.
 *
 * The previous implementation waited for ACTION_UP, then replayed the whole swipe. That made
 * scrolling and map dragging feel delayed: the phone did not begin responding until the user
 * lifted their finger. This service now streams a gesture as short, continued accessibility
 * strokes. The phone receives the initial down promptly and subsequent movement while the finger
 * is still down.
 */
class MirrorTouchService : AccessibilityService() {

    private data class TouchSample(val x: Float, val y: Float, val timeMs: Long)

    private var streamActive = false
    private var dispatchInFlight = false
    private var endRequested = false
    private var currentStroke: GestureDescription.StrokeDescription? = null
    private val pendingSamples = ArrayDeque<TouchSample>()
    private var lastX = 0f
    private var lastY = 0f
    private var lastDispatchTime = 0L
    private var streamGeneration = 0L
    private var targetDisplayId = Display.DEFAULT_DISPLAY

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) updatePhoneImeVisibility()
        // HOME can change the active window set without producing a useful
        // TYPE_WINDOW_STATE_CHANGED package event (notably on Samsung One UI).
        // Publish a separate signal so Phone Screen can restore its rotation promptly.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            _phoneOrientationRevision.value = _phoneOrientationRevision.value + 1
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            // System UI (shade, volume dialog) and keyboards don't change which app is in front.
            if (!pkg.isNullOrBlank() && pkg != "com.android.systemui" && event.className?.contains("InputMethod") != true) {
                _foregroundApp.value = pkg
            }
        }
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) updateHostedInput(event)
    }

    /**
     * Reports whether Android's phone-side input method window is currently present.
     * The car keyboard is shown separately on the head unit; this only observes the IME
     * window on the phone's default display.
     */
    private fun updatePhoneImeVisibility() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            _phoneImeVisible.value = false
            return
        }
        val windowsByDisplay = runCatching { getWindowsOnAllDisplays() }.getOrNull() ?: return
        val phoneWindows = windowsByDisplay.get(Display.DEFAULT_DISPLAY).orEmpty()
        _phoneImeVisible.value = phoneWindows.any { window ->
            window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
        }
    }

    /** Exposes only editable fields belonging to a non-default (hosted) display. */
    private fun updateHostedInput(event: AccessibilityEvent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        // windows exposes only the active display on some Android builds. Hosted app
        // fields live on a secondary Virtual Display, so query the multi-display API.
        val allWindows = runCatching { getWindowsOnAllDisplays() }.getOrNull() ?: return
        val visibleWindows = buildList {
            for (index in 0 until allWindows.size()) addAll(allWindows.valueAt(index))
        }
        val eventWindow = visibleWindows.firstOrNull { it.id == event.windowId }
        val target = HostedAppDisplayController.activeHostedTarget() ?: return
        val (displayId, packageName) = target
        val eventPackage = event.packageName?.toString().orEmpty()
        val eventDisplayId = eventWindow?.displayId
        // Samsung may report a stale/default window ID for hosted activities. Accept the exact
        // hosted package even in that case, but never let an unrelated phone/IME window replace
        // the active hosted input target.
        if (eventPackage.isNotBlank() && eventPackage != packageName && eventDisplayId != displayId) return
        if (eventDisplayId != null && eventDisplayId != displayId && eventPackage != packageName) return

        val eventNode = runCatching { event.source }.getOrNull()
        val node = if (eventNode?.isEditable == true && eventNode.isFocused &&
            (eventPackage.isBlank() || eventPackage == packageName)
        ) {
            eventNode
        } else {
            runCatching { eventNode?.recycle() }
            focusedEditable(displayId, packageName)
        } ?: return
        try {
            if (!node.isEditable || !node.isFocused) return
            val inputType = node.inputType
            _hostedInput.value = HostedInputState(
                text = node.text?.toString().orEmpty(),
                hint = node.hintText?.toString().orEmpty(),
                inputType = inputType,
                password = node.isPassword,
                displayId = displayId,
                packageName = packageName,
            )
        } finally {
            runCatching { node.recycle() }
        }
    }

    private fun focusedEditable(displayId: Int, packageName: String): AccessibilityNodeInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val allWindows = runCatching { getWindowsOnAllDisplays() }.getOrNull() ?: return null
        val displayWindows = allWindows.get(displayId) ?: return null
        for (window in displayWindows) {
            val root = runCatching { window.root }.getOrNull() ?: continue
            val focused = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            runCatching { root.recycle() }
            if (focused?.isEditable == true && focused.isFocused &&
                focused.packageName?.toString() == packageName
            ) return focused
            runCatching { focused?.recycle() }
        }
        return null
    }

    private fun editHostedText(edit: (String, Int, Int) -> String) {
        // Do not depend on an earlier accessibility event: Samsung can omit or delay the
        // focus/text event for a secondary display. Resolve the active hosted field afresh for
        // every key press so the first character works as soon as the user taps the field.
        val (displayId, packageName) = HostedAppDisplayController.activeHostedTarget() ?: return
        val node = focusedEditable(displayId, packageName) ?: return
        try {
            val exposedText = node.text?.toString().orEmpty()
            val hint = node.hintText?.toString().orEmpty()
            // Some hosted widgets expose their placeholder through node.text as well as hintText.
            // Do not turn that placeholder into real content when the first key is entered.
            val old = if (hint.isNotEmpty() && exposedText == hint) "" else exposedText
            val rawStart = node.textSelectionStart
            val rawEnd = node.textSelectionEnd
            val start = rawStart.takeIf { it >= 0 }?.coerceIn(0, old.length)
                ?: if (old.isEmpty()) 0 else old.length
            val end = rawEnd.takeIf { it >= 0 }?.coerceIn(0, old.length) ?: start
            val updated = edit(old, minOf(start, end), maxOf(start, end))
            val cursor = (minOf(start, end) + (updated.length - (old.length - (maxOf(start, end) - minOf(start, end)))))
                .coerceIn(0, updated.length)
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated)
            }
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                // ACTION_SET_TEXT commonly moves the caret to the end; explicitly restore the
                // insertion point so subsequent keys continue at the user's selected position.
                val selection = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
                _hostedInput.value = HostedInputState(
                    text = updated,
                    hint = hint,
                    inputType = node.inputType,
                    password = node.isPassword,
                    displayId = displayId,
                    packageName = packageName,
                )
            }
        } finally {
            runCatching { node.recycle() }
        }
    }

    private fun submitHostedInput() {
        val (displayId, packageName) = HostedAppDisplayController.activeHostedTarget() ?: return
        val node = focusedEditable(displayId, packageName) ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            } else {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
        } finally {
            runCatching { node.recycle() }
        }
    }

    override fun onInterrupt() {
        finishTouch()
    }

    override fun onDestroy() {
        finishTouch()
        instance = null
        _foregroundApp.value = null
        _hostedInput.value = null
        _phoneImeVisible.value = false
        super.onDestroy()
    }

    /** Begin a touch at phone-screen pixel coordinates. */
    fun beginTouch(
        x: Float,
        y: Float,
        eventTimeMs: Long = SystemClock.uptimeMillis(),
        displayId: Int = Display.DEFAULT_DISPLAY,
    ) {
        if (locked()) return
        // A new down supersedes a stale stream, for example after the head unit reconnects.
        clearStream()
        targetDisplayId = displayId
        streamActive = true
        lastX = x.coerceAtLeast(0f)
        lastY = y.coerceAtLeast(0f)
        lastDispatchTime = eventTimeMs

        val path = Path().apply {
            moveTo(lastX, lastY)
            lineTo(lastX, lastY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, SEGMENT_MS, true)
        currentStroke = stroke
        dispatchSegment(stroke)
    }

    /** Add a move sample. It is forwarded as soon as the preceding accessibility segment ends. */
    fun moveTouch(x: Float, y: Float, eventTimeMs: Long = SystemClock.uptimeMillis()) {
        if (!streamActive || endRequested || locked()) return
        val nx = x.coerceAtLeast(0f)
        val ny = y.coerceAtLeast(0f)
        if (hypot(nx - lastX, ny - lastY) < MIN_MOVE_PX) return
        pendingSamples.addLast(TouchSample(nx, ny, eventTimeMs))
        if (!dispatchInFlight) dispatchNextSegment()
    }

    /** Finish the current touch, releasing the phone-side pointer after queued movement. */
    fun endTouch() {
        if (!streamActive) return
        endRequested = true
        if (!dispatchInFlight) dispatchNextSegment()
    }

    /** Back remains available to the floating Back control. */
    fun back() = !locked() && performGlobalAction(GLOBAL_ACTION_BACK)

    private fun locked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun dispatchNextSegment() {
        if (!streamActive || dispatchInFlight) return
        val previous = currentStroke ?: run { clearStream(); return }
        if (!previous.willContinue()) return

        if (pendingSamples.isEmpty()) {
            if (!endRequested) return
            // A zero-length continuation releases the pointer without moving it.
            val releasePath = Path().apply {
                moveTo(lastX, lastY)
                lineTo(lastX, lastY)
            }
            val release = runCatching { previous.continueStroke(releasePath, 0, 1, false) }
                .getOrElse { clearStream(); return }
            currentStroke = release
            dispatchSegment(release)
            return
        }

        val samples = ArrayList<TouchSample>(pendingSamples.size)
        while (pendingSamples.isNotEmpty()) samples += pendingSamples.removeFirst()

        val path = Path().apply {
            moveTo(lastX, lastY)
            samples.forEach { sample ->
                if (abs(sample.x - lastX) > 0.01f || abs(sample.y - lastY) > 0.01f) {
                    lineTo(sample.x, sample.y)
                }
            }
        }
        val last = samples.last()
        val elapsed = (last.timeMs - lastDispatchTime).coerceIn(MIN_SEGMENT_MS, MAX_SEGMENT_MS)
        val willContinue = !endRequested
        val next = runCatching { previous.continueStroke(path, 0, elapsed, willContinue) }
            .getOrElse { clearStream(); return }
        lastX = last.x
        lastY = last.y
        lastDispatchTime = last.timeMs
        currentStroke = next
        dispatchSegment(next)
    }

    private fun dispatchSegment(stroke: GestureDescription.StrokeDescription) {
        if (locked()) { clearStream(); return }
        dispatchInFlight = true
        val generation = streamGeneration
        val builder = GestureDescription.Builder().addStroke(stroke)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && targetDisplayId != Display.DEFAULT_DISPLAY) {
            builder.setDisplayId(targetDisplayId)
        }
        val gesture = builder.build()
        val accepted = runCatching {
            dispatchGesture(gesture, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    // Ignore a late callback from a previous touch if a new finger-down has
                    // already started another stream.
                    if (generation != streamGeneration) return
                    dispatchInFlight = false
                    val finishedStroke = currentStroke
                    if (finishedStroke == null || !finishedStroke.willContinue()) {
                        clearStream()
                    } else {
                        dispatchNextSegment()
                    }
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (generation == streamGeneration) clearStream()
                }
            }, null)
        }.getOrDefault(false)
        if (!accepted && generation == streamGeneration) clearStream()
    }

    private fun finishTouch() {
        if (!streamActive) return
        endTouch()
    }

    private fun clearStream() {
        streamGeneration++
        streamActive = false
        dispatchInFlight = false
        endRequested = false
        currentStroke = null
        targetDisplayId = Display.DEFAULT_DISPLAY
        pendingSamples.clear()
    }

    companion object {
        data class HostedInputState(
            val text: String,
            val hint: String,
            val inputType: Int,
            val password: Boolean,
            val displayId: Int,
            val packageName: String,
        )

        private val _hostedInput = MutableStateFlow<HostedInputState?>(null)
        val hostedInput: StateFlow<HostedInputState?> = _hostedInput

        private val _phoneImeVisible = MutableStateFlow(false)
        val phoneImeVisible: StateFlow<Boolean> = _phoneImeVisible

        private val _phoneOrientationRevision = MutableStateFlow(0)
        val phoneOrientationRevision: StateFlow<Int> = _phoneOrientationRevision

        fun typeHostedText(value: String) {
            instance?.editHostedText { old, start, end -> old.substring(0, start) + value + old.substring(end) }
        }

        fun backspaceHostedText() {
            instance?.editHostedText { old, start, end ->
                if (start != end) old.removeRange(start, end)
                else if (start <= 0) old
                else {
                    val from = if (start >= 2 && Character.isLowSurrogate(old[start - 1]) && Character.isHighSurrogate(old[start - 2])) start - 2 else start - 1
                    old.removeRange(from, start)
                }
            }
        }

        fun submitHostedText() { instance?.submitHostedInput() }
        fun hideHostedKeyboard() { _hostedInput.value = null }

        private const val SEGMENT_MS = 16L
        private const val MIN_SEGMENT_MS = 16L
        private const val MAX_SEGMENT_MS = 80L
        private const val MIN_MOVE_PX = 0.75f

        @Volatile var instance: MirrorTouchService? = null
            private set

        private val _foregroundApp = MutableStateFlow<String?>(null)
        /** The app in front on the phone, as last reported; null without the service. */
        val foregroundApp: StateFlow<String?> = _foregroundApp
    }
}
