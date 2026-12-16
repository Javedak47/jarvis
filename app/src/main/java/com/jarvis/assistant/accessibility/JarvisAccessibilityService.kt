package com.jarvis.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.app.KeyguardManager
import com.jarvis.assistant.apps.ScreenItem
import com.jarvis.assistant.apps.YouTubeAction
import com.jarvis.assistant.agent.SensitiveActions
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import com.jarvis.assistant.Settings
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The agent's hands and eyes. Android only lets an accessibility service read other apps'
 * screens and inject taps, so every phone action goes through here.
 */
class JarvisAccessibilityService : AccessibilityService() {

    @Volatile private var snapshot: ScreenSnapshot? = null

    private data class ReviewedClick(val node: AccessibilityNodeInfo, val clicked: CountDownLatch = CountDownLatch(1))
    @Volatile private var review: ReviewedClick? = null

    /** The task island shown at the top of the screen while Jarvis works. */
    val island by lazy { com.jarvis.assistant.ui.TaskIsland(this) }

    /** The floating bubble shown over other apps (tap to talk). */
    val bubble by lazy { com.jarvis.assistant.ui.FloatingBubble(this) }

    private val bubbleSetting = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "bubble") bubble.refresh()
    }

    /** Hides the bubble when the screen goes off and brings it back after unlocking. */
    private val lockWatcher = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            // The keyguard may lock a few seconds after the screen goes off, so the bubble waits for an unlock.
            bubble.awaitingUnlock = intent.action == Intent.ACTION_SCREEN_OFF
            bubble.refresh()
        }
    }

    override fun onCreate() {
        super.onCreate()
        getSharedPreferences("jarvis", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(bubbleSetting)
        androidx.core.content.ContextCompat.registerReceiver(
            this, lockWatcher,
            android.content.IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) },
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onServiceConnected() {
        instance = this
        // Do not start a microphone foreground service from this background callback on Android 14+.
        // The post-boot notification opens MainActivity, where the user can start it visibly.
        bubble.foreground = foregroundApp()
        bubble.refresh()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType in setOf(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, AccessibilityEvent.TYPE_WINDOWS_CHANGED)) {
            invalidateSnapshot()
        }
        // A new screen or app: the bubble hides inside Jarvis and shows elsewhere.
        if ((event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event?.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) &&
            Settings(this).showBubble) {
            val app = foregroundApp()
            if (app != null && app != bubble.foreground) { bubble.foreground = app; bubble.refresh() }
        }
        val pending = review ?: return
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED &&
            event.windowId == pending.node.windowId && event.source == pending.node) pending.clicked.countDown()
    }
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching { island.hide() }
        runCatching { bubble.destroy() }
        invalidateSnapshot()
        runCatching { getSharedPreferences("jarvis", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(bubbleSetting) }
        runCatching { unregisterReceiver(lockWatcher) }
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** The package of the app window that has focus (not the keyboard, the shade or an overlay). */
    private fun foregroundApp(): String? = runCatching {
        windows.firstOrNull { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused }
            ?.root?.packageName?.toString()
    }.getOrNull()

    // ---- Observation ----

    private fun requireUnlocked() {
        check(!getSystemService(KeyguardManager::class.java).isKeyguardLocked) { "Unlock the device to continue." }
    }

    private fun invalidateSnapshot() {
        val previous = snapshot
        snapshot = null
        previous?.release()
    }

    fun readScreen(maxElements: Int = 300): ScreenSnapshot {
        requireUnlocked()
        val next = ScreenReader.capture(this, maxElements)
        val previous = snapshot
        snapshot = next
        if (previous !== next) previous?.release()
        return next
    }

    private fun element(id: Int): AccessibilityNodeInfo {
        requireUnlocked()
        val seen = snapshot ?: error("Read the screen again.")
        val node = seen.elements[id] ?: error("Element unavailable.")
        check(node.refresh() && node.isVisibleToUser) { "The screen changed. Use the new screen list." }
        return node
    }

    /** The text or description of element [id] on the last screen read ("" if unknown). */
    fun labelOf(id: Int): String {
        val n = snapshot?.elements?.get(id) ?: return ""
        return (n.text ?: n.contentDescription)?.toString().orEmpty()
    }

    /** Hashes the current visible screen for one-shot, screen-bound sensitive-action consent. */
    fun screenFingerprint(): String {
        val current = snapshot ?: return ""
        // Include the full live node values, not only ScreenReader's shortened display text.
        // This binds consent to the complete visible recipient/message text and target bounds.
        val details = current.elements.entries.joinToString("\n") { (id, node) ->
            runCatching {
                val refreshed = node.refresh()
                val bounds = Rect().also { node.getBoundsInScreen(it) }
                listOf(
                    id, refreshed, node.windowId, node.packageName?.toString(), node.className?.toString(),
                    node.viewIdResourceName, node.text?.toString(), node.contentDescription?.toString(),
                    node.hintText?.toString(), bounds.flattenToString(), node.isClickable, node.isLongClickable,
                    node.isEditable, node.isScrollable, node.isCheckable, node.isChecked, node.isEnabled,
                ).joinToString("\u001f")
            }.getOrElse { "$id|unavailable" }
        }
        val visible = "${current.foregroundPackage}\n${current.text}\n$details"
        val digest = MessageDigest.getInstance("SHA-256").digest(visible.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Stable identity for the selected control and its clickable ancestor. This prevents a
     * second Send/Call control on the same screen from reusing the first control's approval.
     */
    private fun targetDescriptor(node: AccessibilityNodeInfo): String? = runCatching {
        check(node.refresh() && node.isVisibleToUser)
        val selectedLabel = (node.text ?: node.contentDescription)?.toString().orEmpty()
        var candidate: AccessibilityNodeInfo? = node
        while (candidate != null && !candidate.isClickable) candidate = candidate.parent
        val target = candidate ?: node
        val bounds = Rect().also { target.getBoundsInScreen(it) }
        val material = listOf(
            selectedLabel, target.windowId, target.packageName?.toString(), target.className?.toString(),
            target.viewIdResourceName, target.text?.toString(), target.contentDescription?.toString(),
            bounds.flattenToString(), target.isClickable, target.isEnabled,
        ).joinToString("\u001f")
        MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** Approval is granted only when exactly one visible sensitive control of this kind exists. */
    fun uniqueSensitiveTargetDescriptor(kind: SensitiveActions.ActionKind): String? {
        val candidates = snapshot?.elements?.values.orEmpty().mapNotNull { node ->
            val label = (node.text ?: node.contentDescription)?.toString().orEmpty()
            if (SensitiveActions.labelMatchesActionKind(kind, label)) targetDescriptor(node) else null
        }.distinct()
        return candidates.singleOrNull()
    }

    fun targetDescriptor(id: Int): String? =
        snapshot?.elements?.get(id)?.let(::targetDescriptor)

    fun targetDescriptorAt(x: Float, y: Float): String? {
        val hit = snapshot?.elements?.values?.filter { node ->
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            bounds.contains(x.toInt(), y.toInt())
        }?.minByOrNull { node ->
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            bounds.width().toLong() * bounds.height().toLong()
        } ?: return null
        return targetDescriptor(hit)
    }

    /** Screenshot as JPEG, scaled so its width is at most [maxWidth]. Returns bytes and the scale used. */
    @RequiresApi(Build.VERSION_CODES.R)
    fun screenshot(maxWidth: Int = 720): Pair<ByteArray, Float> {
        requireUnlocked()
        check(Settings(this).allowScreenshots) { "Screenshots are turned off in Settings." }
        val latch = CountDownLatch(1)
        var result: Pair<ByteArray, Float>? = null
        var error: String? = null
        // The whole display, like the element list, so dialogs and the keyboard are in the picture too.
        takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(shot: ScreenshotResult) {
                val hw = Bitmap.wrapHardwareBuffer(shot.hardwareBuffer, shot.colorSpace)
                val full = hw?.copy(Bitmap.Config.ARGB_8888, false)
                shot.hardwareBuffer.close()
                if (full == null) { error = "could not decode screenshot"; latch.countDown(); return }
                val scale = (maxWidth.toFloat() / full.width).coerceAtMost(1f)
                val scaled = Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
                val bytes = ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 70, it) }.toByteArray()
                result = bytes to scale
                latch.countDown()
            }

            override fun onFailure(errorCode: Int) {
                error = "screenshot failed (code $errorCode)"
                latch.countDown()
            }
        })
        latch.await(5, TimeUnit.SECONDS)
        return result ?: throw IllegalStateException(error ?: "screenshot timed out")
    }

    // ---- Actions ----

    /**
     * Taps element [id]. A control that sends, calls, pays or deletes is only tapped when [confirmed] (the person said
     * yes in this task, or turned off "Ask before calls and messages"); otherwise the person is asked to tap it themselves.
     */
    fun tap(
        id: Int,
        canAct: () -> Boolean,
        confirmed: Boolean = false,
        approvedKind: SensitiveActions.ActionKind? = null,
        expectedScreenFingerprint: String? = null,
    ): String {
        if (confirmed && expectedScreenFingerprint != null) {
            readScreen()
            if (screenFingerprint() != expectedScreenFingerprint) return SensitiveActions.MANUAL
        }
        val node = element(id)
        val label = node.text?.toString()?.ifBlank { null } ?: node.contentDescription?.toString().orEmpty()
        val currentKind = SensitiveActions.kindForConfirmation(label, approvedKind)
        if (!SensitiveActions.confirmationMatches(currentKind, approvedKind, confirmed)) return SensitiveActions.MANUAL
        if (!canAct()) return "Task stopped."
        if (node.isEditable) {
            return if (node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) || node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                "Tapped text field." else "Could not focus field."
        }
        if (SensitiveActions.needsConfirmation(label) && !confirmed) return waitForUserTap(node, label, canAct)
        // Lists often make the row clickable, not the text inside it.
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "Tapped [$id]."
        val b = Rect().also { node.getBoundsInScreen(it) }
        return if (tapAt(b.exactCenterX(), b.exactCenterY())) "Tapped [$id]." else "Tap on [$id] failed."
    }

    /** A plain tap at a screen point, for controls that ignore the accessibility click. */
    private fun tapAt(x: Float, y: Float): Boolean = gesture(Path().apply { moveTo(x, y); lineTo(x + 1, y + 1) }, 60)

    /** The label of the smallest listed element under the point (x, y), for checking what a tap there would press. */
    fun labelAt(x: Float, y: Float): String {
        val r = Rect()
        val hit = snapshot?.elements?.values?.filter { n -> n.getBoundsInScreen(r); r.contains(x.toInt(), y.toInt()) }
            ?.minByOrNull { n -> n.getBoundsInScreen(r); r.width().toLong() * r.height() } ?: return ""
        return (hit.text ?: hit.contentDescription)?.toString().orEmpty()
    }

    /** Re-read the live screen and verify the current hit target before dispatching a coordinate tap. */
    fun tapPoint(
        x: Float,
        y: Float,
        confirmed: Boolean = false,
        approvedKind: SensitiveActions.ActionKind? = null,
        expectedScreenFingerprint: String? = null,
    ): String {
        readScreen()
        if (confirmed && expectedScreenFingerprint != null && screenFingerprint() != expectedScreenFingerprint)
            return SensitiveActions.MANUAL
        val currentKind = SensitiveActions.kindForConfirmation(labelAt(x, y), approvedKind)
        if (!SensitiveActions.confirmationMatches(currentKind, approvedKind, confirmed)) return SensitiveActions.MANUAL
        return if (tapAt(x, y)) "Tapped point." else "Tap failed."
    }

    fun longPress(
        id: Int,
        confirmed: Boolean = false,
        expectedScreenFingerprint: String? = null,
    ): String {
        if (confirmed && expectedScreenFingerprint != null) {
            readScreen()
            if (screenFingerprint() != expectedScreenFingerprint) return SensitiveActions.MANUAL
        }
        val node = element(id)
        if (!confirmed) return SensitiveActions.MANUAL
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isLongClickable) target = target.parent
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return "Long-pressed [$id]."
        val b = Rect().also { node.getBoundsInScreen(it) }
        return if (gesture(Path().apply { moveTo(b.exactCenterX(), b.exactCenterY()); lineTo(b.exactCenterX() + 1, b.exactCenterY() + 1) }, 800))
            "Long-pressed [$id]." else "Long press failed."
    }

    fun swipe(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long,
        confirmed: Boolean = false,
        expectedScreenFingerprint: String? = null,
    ): Boolean {
        if (!confirmed) return false
        if (expectedScreenFingerprint != null) {
            readScreen()
            if (screenFingerprint() != expectedScreenFingerprint) return false
        }
        return dispatchSwipe(x1, y1, x2, y2, durationMs)
    }

    private fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean =
        gesture(Path().apply { moveTo(x1, y1); lineTo(x2, y2) }, durationMs)

    private fun gesture(path: Path, durationMs: Long): Boolean {
        requireUnlocked()
        val latch = CountDownLatch(1)
        var ok = false
        val desc = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, durationMs)).build()
        val dispatched = dispatchGesture(desc, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { ok = true; latch.countDown() }
            override fun onCancelled(gestureDescription: GestureDescription?) { latch.countDown() }
        }, null)
        if (!dispatched) return false
        latch.await(durationMs + 3000, TimeUnit.MILLISECONDS)
        return ok
    }

    /** The person performs the final click. A matching event resumes observation exactly once. */
    private fun waitForUserTap(node: AccessibilityNodeInfo, label: String, canAct: () -> Boolean): String {
        var target = node
        while (!target.isClickable) target = target.parent ?: return SensitiveActions.MANUAL
        val pending = ReviewedClick(target)
        review = pending
        try {
            android.os.Handler(mainLooper).post {
                if (canAct() && review === pending) android.widget.Toast.makeText(this,
                    "Review the screen and tap ${label.take(60).ifBlank { "the control" }} to continue.", android.widget.Toast.LENGTH_LONG).show()
            }
            val end = SystemClock.elapsedRealtime() + 30_000
            while (canAct() && SystemClock.elapsedRealtime() < end) {
                requireUnlocked()
                if (pending.clicked.await(150, TimeUnit.MILLISECONDS)) return "Tapped by you."
                if (rootInActiveWindow?.windowId != node.windowId) break
            }
            return SensitiveActions.MANUAL
        } finally {
            review = null
        }
    }

    fun tapVideoResult(id: Int, title: String): String {
        val node = element(id)
        val item = ScreenItem(id, (node.contentDescription ?: node.text)?.toString().orEmpty(), node.isClickable)
        check(node.packageName == YouTubeAction.packageName && YouTubeAction.pickResult(listOf(item)) == item &&
            YouTubeAction.titleOf(item) == title) { "Video result changed." }
        return if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) "Tapped video." else "Tap failed."
    }

    /**
     * Types [text] into element [id] (or the focused field). [submit] presses Enter, which is done for search boxes only:
     * in a chat, Enter can send the message, which needs the person's confirmation like the Send button.
     */
    fun typeText(id: Int?, text: String, submit: Boolean): String {
        val target = id ?: readScreen().elements.entries.firstOrNull { it.value.isFocused && it.value.isEditable }?.key
            ?: findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused -> snapshot?.elements?.entries?.firstOrNull { it.value == focused }?.key }
            ?: error("No text field is focused. Tap the field first, or pass its element_id.")
        val node = element(target)
        check(node.isEditable) { "Element [$target] is not a text field." }
        if (!node.isFocused) node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return "Could not type into that element (is it a text field?)."
        if (!submit) return "Typed text."
        if (!SensitiveActions.canPressEnter(SensitiveActions.isSearchField(node))) {
            return "Typed text. Enter was not pressed because this may send it; tap the search or send button instead."
        }
        val entered = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        return if (entered) "Typed text and pressed enter." else "Typed text, but could not press enter; tap the search button instead."
    }

    fun scroll(id: Int?, direction: String): String {
        if (id != null) {
            var target: AccessibilityNodeInfo? = element(id)
            while (target != null && !target.isScrollable) target = target.parent
            val action = if (direction == "down" || direction == "right") AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (target != null && target.performAction(action)) return "Scrolled $direction."
        }
        val scrollable = readScreen().elements.values.firstOrNull { it.isScrollable }
        val action = if (direction in setOf("down", "right")) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        if (scrollable?.performAction(action) == true) return "Scrolled $direction."
        // Never synthesize horizontal feed swipes as a "scroll": they can archive, delete,
        // or otherwise mutate an item in third-party apps. Use a real scrollable node only.
        if (!SensitiveActions.canFallbackScroll(direction)) return "Scroll unavailable: horizontal gestures require explicit confirmation.";
        // Vertical fallback is retained for custom-drawn feeds when no scrollable node is exposed.
        val m = resources.displayMetrics
        val cx = m.widthPixels / 2f
        val cy = m.heightPixels / 2f
        val dy = m.heightPixels * 0.3f
        val ok = when (direction) {
            "down" -> dispatchSwipe(cx, cy + dy, cx, cy - dy, 350)
            else -> dispatchSwipe(cx, cy - dy, cx, cy + dy, 350)
        }
        return if (ok) "Swiped to scroll $direction." else "Scroll unavailable."
    }

    fun pressKey(key: String): String {
        requireUnlocked()
        val action = when (key) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "screenshot" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_TAKE_SCREENSHOT else return "Screenshots by voice need Android 9 or newer."
            "lock" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_LOCK_SCREEN else return "Locking by voice needs Android 9 or newer."
            else -> return "Unknown key '$key'."
        }
        return if (performGlobalAction(action)) "Pressed $key." else "Could not press $key."
    }

    /** Launches the best-matching installed app by its visible name (or package name). */
    fun openApp(name: String): String {
        requireUnlocked()
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
        val q = name.trim().lowercase()
        // App launches are externally visible actions: accept only an exact installed label or
        // package-name match. Prefix/substring matching can turn an ASR fragment into the wrong app.
        val match = apps.firstOrNull { it.first.trim().equals(q, ignoreCase = true) || it.second.equals(q, ignoreCase = true) }
            ?: return "No exact installed app matches '$name'. Say the full app name to open it."
        val intent = pm.getLaunchIntentForPackage(match.second)
            ?: return "'${match.first}' has no launch screen."
        // Accessibility services are allowed to start activities from the background.
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        return "Opened ${match.first} (${match.second})."
    }

    /** Starts [intent] from the background (accessibility services are allowed to). False if nothing can handle it. */
    fun launch(intent: Intent): Boolean = try {
        requireUnlocked()
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: RuntimeException) {
        false
    }

    /**
     * Launches an app. Uses its launcher activity when that is known (works for apps without a default launch intent,
     * cloned apps and some manufacturer apps), otherwise the package's default launch intent.
     * True if Android accepted the launch (see [waitForForeground] to confirm).
     */
    fun openPackage(packageName: String, activity: String? = null): Boolean {
        if (activity != null) {
            val direct = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(packageName, activity).addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            if (launch(direct)) return true
        }
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return launch(intent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
    }

    /** Waits until [packageName] is the app in front, up to [timeoutMs]. Must not be called on the main thread. */
    fun waitForForeground(packageName: String, timeoutMs: Long): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (rootInActiveWindow?.packageName?.toString() == packageName) return true
            Thread.sleep(150)
        }
        return false
    }

    /** Taps the visible element whose text or description is [text]. */
    fun tapByText(text: String, canAct: () -> Boolean): String {
        val seen = readScreen()
        val matches = seen.elements.filterValues { (it.text ?: it.contentDescription)?.toString().equals(text, ignoreCase = true) }
        val id = matches.keys.singleOrNull() ?: return "Choose the control on your phone."
        // The person said "tap <label>" themselves, which is their confirmation even for Send.
        return tap(id, canAct, confirmed = true)
    }

    companion object {
        @Volatile var instance: JarvisAccessibilityService? = null
            private set
    }
}
