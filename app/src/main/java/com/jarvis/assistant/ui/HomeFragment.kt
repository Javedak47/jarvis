package com.jarvis.assistant.ui

import android.app.ActivityManager
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.jarvis.assistant.CrashReporter
import com.jarvis.assistant.R
import com.jarvis.assistant.Settings
import com.jarvis.assistant.memory.MemoryActivity
import com.jarvis.assistant.memory.ChatStore
import com.jarvis.assistant.databinding.FragmentHomeBinding
import com.jarvis.assistant.service.JarvisService
import com.jarvis.assistant.runtime.EmbeddedRuntime
import com.jarvis.assistant.runtime.DeviceCapabilities
import com.jarvis.assistant.service.JarvisService.Companion.Phase
import kotlin.math.sin

class HomeFragment : Fragment() {

    private var _ui: FragmentHomeBinding? = null
    private val ui get() = _ui!!
    private lateinit var settings: Settings
    private lateinit var telemetryVoice: TextView
    private lateinit var waveform: WaveformView
    private lateinit var batteryValue: TextView
    private lateinit var ramValue: TextView
    private val telemetryHandler = Handler(Looper.getMainLooper())
    private val telemetryTick = object : Runnable {
        override fun run() {
            if (_ui == null || !isResumed) return
            refreshTelemetry()
            telemetryHandler.postDelayed(this, 900L)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        _ui = FragmentHomeBinding.inflate(inflater, container, false)
        settings = Settings(requireContext())
        ui.root.background = GridHudDrawable(resources.displayMetrics.density)
        installSciFiHud()

        ui.powerButton.setOnClickListener {
            if (JarvisService.running) JarvisService.stop(requireContext()) else startJarvis()
            ui.root.postDelayed({ if (_ui != null) refresh() }, 400)
        }
        ui.abortButton.setOnClickListener { if (JarvisService.running) startJarvis(JarvisService.ACTION_STOP_TASK) }
        ui.talkButton.setOnClickListener { startJarvis(JarvisService.ACTION_LISTEN) }
        ui.routinesButton.setOnClickListener { startActivity(Intent(requireContext(), RoutinesActivity::class.java)) }
        ui.historyButton.setOnClickListener {
            val conversationId = ChatStore.get(requireContext()).activeConversationId()
            startActivity(
                Intent(requireContext(), MemoryActivity::class.java)
                    .putExtra(MemoryActivity.EXTRA_HISTORY, true)
                    .putExtra(MemoryActivity.EXTRA_CONVERSATION_ID, conversationId)
            )
        }
        ui.chatsButton.setOnClickListener {
            startActivity(Intent(requireContext(), ChatsActivity::class.java))
        }
        ui.sendButton.setOnClickListener { runTypedCommand() }
        ui.commandInput.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEND) { runTypedCommand(); true } else false
        }
        ui.crashShare.setOnClickListener {
            val report = CrashReporter.pending(requireContext()) ?: return@setOnClickListener
            startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Jarvis crash report")
                    .putExtra(Intent.EXTRA_TEXT, report),
                getString(R.string.crash_share_title),
            ))
            CrashReporter.dismiss(requireContext())
            refresh()
        }
        ui.crashDismiss.setOnClickListener { CrashReporter.dismiss(requireContext()); refresh() }
        ui.modelPill.setOnClickListener { (activity as? MainActivity)?.goTo(R.id.nav_models) }
        ui.setupBanner.setOnClickListener {
            val capabilities = DeviceCapabilities.detect(
                requireContext(), settings, EmbeddedRuntime.get(requireContext())
            )
            val needsModel = settings.credentialDecryptionFailed ||
                (!capabilities.chatConfigured && !capabilities.localModelReady)
            (activity as? MainActivity)?.goTo(if (needsModel) R.id.nav_models else R.id.nav_settings)
        }
        return ui.root
    }

    private fun installSciFiHud() {
        val content = ui.scroll.getChildAt(0) as? LinearLayout ?: return
        val coreCard = ui.reactor.parent?.parent as? View ?: return
        (coreCard as? com.google.android.material.card.MaterialCardView)?.apply {
            radius = dp(5).toFloat()
            setCardBackgroundColor(Color.rgb(5, 7, 12))
            strokeWidth = dp(1)
            setStrokeColor(android.content.res.ColorStateList.valueOf(Color.rgb(35, 107, 128)))
        }
        val coreIndex = content.indexOfChild(coreCard)
        if (coreIndex < 0) return

        ui.statusLabel.textSize = 17f
        ui.statusLabel.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        ui.statusLabel.setTextColor(Color.rgb(104, 232, 255))
        ui.statusLabel.gravity = Gravity.CENTER
        ui.statusLabel.setPadding(0, dp(10), 0, dp(5))
        (ui.statusLabel.parent as? ViewGroup)?.removeView(ui.statusLabel)

        val hud = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        hud.addView(ui.statusLabel, LinearLayout.LayoutParams(-1, -2))
        hud.addView(buildTelemetryRow(), LinearLayout.LayoutParams(-1, dp(88)))
        hud.addView(buildRotaryDeck(), LinearLayout.LayoutParams(-1, dp(236)))
        hud.addView(buildHomeShortcuts(), LinearLayout.LayoutParams(-1, dp(48)))
        content.addView(hud, coreIndex + 1)

        ui.statusText.visibility = View.GONE
        ui.capabilityStatus.visibility = View.GONE
        ui.powerButton.visibility = View.GONE
        ui.wakeExample.visibility = View.GONE

        ui.reactor.layoutParams = ui.reactor.layoutParams.apply {
            width = dp(260)
            height = dp(260)
        }
        ui.reactor.contentDescription = "Animated Jarvis arc reactor status indicator"
    }

    private fun buildHomeShortcuts(): View {
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val shortcuts = listOf(
            ui.chatsButton to "CHATS",
            ui.routinesButton to "ROUTINES",
            ui.historyButton to "TASK HISTORY",
        )
        shortcuts.forEachIndexed { index, (button, label) ->
            (button.parent as? ViewGroup)?.removeView(button)
            button.visibility = View.VISIBLE
            button.text = label
            button.textSize = 10f
            button.maxLines = 1
            button.contentDescription = label
            val params = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                if (index > 0) marginStart = dp(5)
            }
            row.addView(button, params)
        }
        return row
    }

    private fun buildTelemetryRow(): View {
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val battery = telemetryCard("POWER", "--%", "BATTERY")
        batteryValue = battery.second
        val memory = telemetryCard("MEMORY", "--%", "RAM USED")
        ramValue = memory.second
        val voice = telemetryCard("VOICE", "STANDBY", "ACTIVITY")
        telemetryVoice = voice.second
        waveform = WaveformView(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(22)).apply { topMargin = dp(2) }
        }
        voice.first.addView(waveform)
        listOf(battery.first, memory.first, voice.first).forEachIndexed { index, card ->
            val lp = LinearLayout.LayoutParams(0, -1, 1f).apply {
                if (index > 0) marginStart = dp(7)
            }
            row.addView(card, lp)
        }
        return row
    }

    private fun telemetryCard(label: String, initial: String, sub: String): Pair<LinearLayout, TextView> {
        val card = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(7), dp(6), dp(5))
            background = hudBackground(Color.rgb(10, 17, 25), Color.rgb(33, 105, 124))
        }
        card.addView(labelView(label, 9f, Color.rgb(93, 192, 213)))
        val value = labelView(initial, 16f, Color.rgb(221, 247, 255)).apply {
            setPadding(0, dp(2), 0, dp(1))
        }
        card.addView(value)
        card.addView(labelView(sub, 8f, Color.rgb(104, 126, 142)))
        return card to value
    }

    private fun buildRotaryDeck(): View {
        val frame = FrameLayout(requireContext()).apply {
            contentDescription = "Rotary control deck. Center power, Voice, Apps, Models and Settings shortcuts."
        }
        val ring = View(requireContext()).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(7, 10, 16))
                setStroke(dp(1), Color.rgb(34, 132, 154))
            }
        }
        frame.addView(ring, FrameLayout.LayoutParams(dp(214), dp(214), Gravity.CENTER))
        val outer = View(requireContext()).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), Color.rgb(91, 49, 75))
            }
        }
        frame.addView(outer, FrameLayout.LayoutParams(dp(228), dp(228), Gravity.CENTER))

        val power = dialButton("⏻", "POWER", Color.rgb(255, 75, 104)).apply {
            textSize = 18f
            maxLines = 1
            setOnClickListener { ui.powerButton.performClick() }
        }
        frame.addView(power, FrameLayout.LayoutParams(dp(76), dp(76), Gravity.CENTER))

        val voice = dialButton("", "VOICE", Color.rgb(87, 225, 255)).apply {
            setOnClickListener { startJarvis(JarvisService.ACTION_LISTEN) }
        }
        val apps = dialButton("", "APPS", Color.rgb(255, 91, 120)).apply {
            setOnClickListener {
                startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))
            }
        }
        val models = dialButton("AI", "MODELS", Color.rgb(87, 225, 255)).apply {
            setOnClickListener { (activity as? MainActivity)?.goTo(R.id.nav_models) }
        }
        val settingsButton = dialButton("⚙", "SETTINGS", Color.rgb(87, 225, 255)).apply {
            setOnClickListener { (activity as? MainActivity)?.goTo(R.id.nav_settings) }
        }
        frame.addView(voice, FrameLayout.LayoutParams(dp(66), dp(48), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(1) })
        frame.addView(apps, FrameLayout.LayoutParams(dp(66), dp(48), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(1) })
        frame.addView(models, FrameLayout.LayoutParams(dp(66), dp(48), Gravity.CENTER_VERTICAL or Gravity.START).apply { leftMargin = dp(1) })
        frame.addView(settingsButton, FrameLayout.LayoutParams(dp(66), dp(48), Gravity.CENTER_VERTICAL or Gravity.END).apply { rightMargin = dp(1) })
        return frame
    }

    private fun dialButton(glyph: String, label: String, color: Int): TextView =
        TextView(requireContext()).apply {
            text = "$glyph\n$label"
            gravity = Gravity.CENTER
            textSize = 9f
            setLineSpacing(0f, 0.92f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(color)
            isClickable = true
            isFocusable = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(8, 13, 20))
                setStroke(dp(1), Color.argb(150, Color.red(color), Color.green(color), Color.blue(color)))
            }
            elevation = dp(3).toFloat()
        }

    private fun labelView(value: String, size: Float, color: Int) =
        TextView(requireContext()).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            typeface = Typeface.create("monospace", Typeface.BOLD)
            setTextColor(color)
            maxLines = 1
        }

    private fun hudBackground(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(3).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun refreshTelemetry() {
        val ctx = context ?: return
        val battery = ctx.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        batteryValue.text = if (battery in 0..100) "$battery%" else "N/A"

        val manager = ctx.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        manager?.getMemoryInfo(info)
        val used = if (info.totalMem > 0L) {
            (((info.totalMem - info.availMem).toDouble() / info.totalMem) * 100.0).toInt().coerceIn(0, 100)
        } else -1
        ramValue.text = if (used >= 0) "$used%" else "N/A"

        val listening = JarvisService.running && JarvisService.phase == Phase.LISTENING
        telemetryVoice.text = if (listening) "LIVE" else "STANDBY"
        telemetryVoice.setTextColor(if (listening) Color.rgb(255, 86, 113) else Color.rgb(221, 247, 255))
        waveform.active = listening
        waveform.invalidate()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onResume() {
        super.onResume()
        if (_ui == null) return
        activity?.findViewById<View>(R.id.nav)?.visibility = View.GONE
        ui.reactor.animate = true
        ui.reactor.setAnimationRunning(true)
        JarvisService.statusListener = { if (_ui != null) refresh() }
        refresh()
        telemetryHandler.removeCallbacks(telemetryTick)
        telemetryHandler.post(telemetryTick)
    }

    override fun onPause() {
        _ui?.reactor?.setAnimationRunning(false)
        super.onPause()
        telemetryHandler.removeCallbacks(telemetryTick)
        activity?.findViewById<View>(R.id.nav)?.visibility = View.VISIBLE
        JarvisService.statusListener = null
    }

    override fun onDestroyView() {
        telemetryHandler.removeCallbacks(telemetryTick)
        _ui?.reactor?.setAnimationRunning(false)
        _ui = null
        super.onDestroyView()
    }

    private fun refresh() {
        val ctx = requireContext()
        ui.wakeExample.text = getString(R.string.wake_example, settings.wakePromptPhrase)
        val capabilities = DeviceCapabilities.detect(ctx, settings, EmbeddedRuntime.get(ctx))
        fun state(available: Boolean) = if (available) "Available" else "Not available"
        ui.capabilityStatus.text = listOf(
            "AI Chat: ${state(capabilities.chatConfigured || capabilities.localModelReady)}",
            "Text to speech: ${state(capabilities.textToSpeechAvailable)}",
            "Speech recognition: ${state(capabilities.speechRecognitionAvailable)}",
            "Wake word model: ${state(capabilities.wakeWordAvailable)}",
            "Phone control: ${state(capabilities.phoneControlActive)}",
            "On-device AI model: ${state(capabilities.localModelReady)}",
        ).joinToString("\n")
        val running = JarvisService.running
        val phase = if (running) JarvisService.phase else Phase.OFF
        ui.reactor.mode = when (phase) {
            Phase.OFF -> ArcReactorView.Mode.OFF
            Phase.IDLE -> ArcReactorView.Mode.IDLE
            Phase.LISTENING -> ArcReactorView.Mode.LISTENING
            Phase.WORKING -> ArcReactorView.Mode.WORKING
        }
        ui.statusLabel.text = when (phase) {
            Phase.OFF -> getString(R.string.phase_off)
            Phase.IDLE -> getString(R.string.phase_ready)
            Phase.LISTENING -> getString(R.string.phase_listening)
            Phase.WORKING -> getString(R.string.phase_working)
        }
        ui.statusText.text = if (running) JarvisService.status else getString(R.string.home_off_status)
        val last = JarvisService.lastResult
        ui.lastResult.visibility = if (last != null && phase != Phase.WORKING) View.VISIBLE else View.GONE
        ui.lastResult.text = getString(R.string.last_task, last)
        ui.abortButton.visibility = if (phase == Phase.WORKING) View.VISIBLE else View.GONE

        ui.powerButton.text = getString(if (running) R.string.turn_off else R.string.turn_on)
        ui.powerButton.backgroundTintList = android.content.res.ColorStateList.valueOf(ctx.getColor(if (running) R.color.surface_high else R.color.accent))
        ui.powerButton.setTextColor(ctx.getColor(if (running) R.color.text else R.color.on_accent))
        ui.powerButton.iconTint = android.content.res.ColorStateList.valueOf(ctx.getColor(if (running) R.color.text else R.color.on_accent))

        ui.crashCard.visibility = if (CrashReporter.pending(ctx) != null) View.VISIBLE else View.GONE
        val primary = settings.primary()
        val hasOnDevice = settings.embeddedRuntimeEnabled && EmbeddedRuntime.get(ctx).isSupported()
        ui.modelPill.text = primary?.name ?: if (hasOnDevice) getString(R.string.on_device_ai) else getString(R.string.add_a_model)

        val missing = Setup.remaining(ctx).filter { it.required }.map { getString(it.title).lowercase() } +
            (if (!capabilities.chatConfigured && !capabilities.localModelReady) listOf(getString(R.string.setup_needs_model)) else emptyList())
        ui.setupBanner.visibility = if (settings.credentialDecryptionFailed || missing.isNotEmpty()) View.VISIBLE else View.GONE
        ui.setupBannerText.text = if (settings.credentialDecryptionFailed) {
            "Saved API Key could not be decrypted. Open Models and enter the API Key again."
        } else {
            getString(R.string.setup_banner, missing.joinToString(", "))
        }
        refreshTelemetry()
    }

    private fun runTypedCommand() {
        val task = ui.commandInput.text.toString().trim()
        if (task.isEmpty()) return
        if (startJarvis(JarvisService.ACTION_RUN, task)) {
            ui.commandInput.setText("")
            requireActivity().moveTaskToBack(true)
        }
    }

    private fun startJarvis(action: String? = null, task: String? = null): Boolean {
        val started = JarvisService.start(requireContext(), action, task)
        if (!started) {
            val micGranted = androidx.core.content.ContextCompat.checkSelfPermission(
                requireContext(), android.Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (micGranted) {
                Toast.makeText(requireContext(), getString(R.string.boot_start_failed), Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(requireContext(), getString(R.string.needs_mic), Toast.LENGTH_LONG).show()
                requireActivity().requestPermissions(Setup.PERMISSIONS, 1)
            }
        }
        return started
    }


    private class GridHudDrawable(private val density: Float) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(18, 67, 178, 203)
            strokeWidth = (0.55f * density).coerceAtLeast(0.5f)
        }
        override fun draw(canvas: Canvas) {
            canvas.drawColor(Color.rgb(5, 5, 8))
            val step = 26f * density
            var x = bounds.left.toFloat()
            while (x <= bounds.right) {
                canvas.drawLine(x, bounds.top.toFloat(), x, bounds.bottom.toFloat(), paint)
                x += step
            }
            var y = bounds.top.toFloat()
            while (y <= bounds.bottom) {
                canvas.drawLine(bounds.left.toFloat(), y, bounds.right.toFloat(), y, paint)
                y += step
            }
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
        @Suppress("DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    private class WaveformView(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND }
        var active = false
        private val started = System.currentTimeMillis()
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val count = 23
            val step = width.toFloat() / (count + 1)
            val center = height / 2f
            val time = (System.currentTimeMillis() - started) / 180f
            for (i in 0 until count) {
                val envelope = if (active) (0.22f + 0.78f * kotlin.math.abs(sin(time + i * 0.57f))) else 0.12f
                val h = (height * 0.82f * envelope).coerceAtLeast(2f)
                paint.color = if (active) Color.rgb(255, 72, 104) else Color.rgb(50, 103, 119)
                canvas.drawLine(step * (i + 1), center - h / 2f, step * (i + 1), center + h / 2f, paint)
            }
            if (active && isAttachedToWindow) postInvalidateOnAnimation()
        }
    }
}
