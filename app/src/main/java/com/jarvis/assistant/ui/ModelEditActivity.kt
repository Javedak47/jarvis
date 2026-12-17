package com.jarvis.assistant.ui

import android.os.Bundle
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.core.widget.doAfterTextChanged
import androidx.activity.OnBackPressedCallback
import com.jarvis.assistant.ai.AiMode
import com.jarvis.assistant.ai.Endpoints
import com.jarvis.assistant.ai.GeminiModels
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jarvis.assistant.ApiKind
import com.jarvis.assistant.ModelProfile
import com.jarvis.assistant.PROVIDERS
import com.jarvis.assistant.ProviderPreset
import com.jarvis.assistant.R
import com.jarvis.assistant.Settings
import com.jarvis.assistant.editedApiKey
import com.jarvis.assistant.agent.Llm
import com.jarvis.assistant.databinding.ActivityModelEditBinding

internal fun customRemoteRequiresApiKey(url: String): Boolean = !Endpoints.isLoopback(url)

internal fun freeKeyUrlForProvider(providerId: String): String? = when (providerId) {
    "gemini" -> "https://aistudio.google.com/apikey"
    "groq" -> "https://console.groq.com/keys"
    else -> null
}

internal fun sanitizeApiKey(value: String): String =
    value.trim().trim('"', '\'').trim().replace(Regex("[\\r\\n\\t]"), "").trim()

internal fun isRecognizedFreeKey(providerId: String, value: String): Boolean {
    val key = sanitizeApiKey(value)
    return when (providerId) {
        "gemini" -> key.startsWith("AIza") || key.startsWith("AQ.")
        "groq" -> Regex("^gsk_[A-Za-z0-9]{20,}$").matches(key)
        else -> false
    }
}

/** Add a new model, or edit/delete an existing one. */
class ModelEditActivity : AppCompatActivity() {

    private lateinit var ui: ActivityModelEditBinding
    private lateinit var settings: Settings
    private var existing: ModelProfile? = null
    private var preset: ProviderPreset = PROVIDERS.firstOrNull { it.id == "gemini" } ?: PROVIDERS.first()
    private val efforts = listOf("low", "medium", "high", "xhigh", "max")
    private var successfullyTested: ModelProfile? = null
    private var lastFailedTestProfile: ModelProfile? = null
    private var clearApiKeyRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finishAfterTestCheck()
        })
        ui = ActivityModelEditBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ui.root.padForSystemBars()
        settings = Settings(this)
        existing = intent.getStringExtra(EXTRA_ID)?.let { id -> settings.profiles().firstOrNull { it.id == id } }
        if (settings.credentialDecryptionFailed) {
            ui.testResult.visibility = View.VISIBLE
            ui.testResult.setTextColor(color(R.color.danger))
            ui.testResult.text = "Saved API Key could not be decrypted. Please enter the API Key again and Save it."
        }

        ui.pageTitle.text = getString(if (existing == null) R.string.add_model else R.string.edit_model)
        ui.delete.visibility = if (existing == null) View.GONE else View.VISIBLE
        ui.back.setOnClickListener { finishAfterTestCheck() }
        ui.delete.setOnClickListener { confirmDelete() }
        ui.testButton.setOnClickListener { test() }
        ui.freeKeyButton.setOnClickListener {
            freeKeyUrlForProvider(preset.id)?.let { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }
        ui.pasteKeyButton.setOnClickListener { pasteRecognizedKey() }
        installExplicitClearKeyAction()
        ui.saveButton.setOnClickListener { save() }

        PROVIDERS.forEach { ui.providerChips.addChoice(it.label.substringBefore(" ("), it.id) }
        efforts.forEach { ui.effortChips.addChoice(EFFORTS[it]?.let(::getString) ?: it.replaceFirstChar(Char::uppercase), it) }

        val start = existing
        if (start != null) {
            preset = start.preset
            ui.name.setText(start.name)
            ui.apiKey.setText(start.toConfig().apiKey)
            ui.model.setText(start.model)
            ui.baseUrl.setText(start.toConfig().baseUrl)
            ui.effortChips.select(start.effort)
            ui.primarySwitch.isChecked = settings.primaryId == start.id
        } else {
            applyPresetDefaults(preset, previous = null)
            ui.effortChips.select("medium")
            ui.primarySwitch.isChecked = settings.profiles().isEmpty()
        }
        ui.providerChips.select(preset.id)
        showFieldsFor(preset)
        updateKeyActions()

        var lastUrl = ui.baseUrl.text.toString()
        val invalidateTest = {
            successfullyTested = null
            lastFailedTestProfile = null
            ui.testResult.visibility = View.GONE
        }
        ui.name.doAfterTextChanged { invalidateTest() }
        ui.apiKey.doAfterTextChanged { invalidateTest() }
        ui.model.doAfterTextChanged { invalidateTest() }
        ui.baseUrl.doAfterTextChanged {
            val next = it.toString()
            if (!Endpoints.sameOrigin(lastUrl, next)) ui.apiKey.text?.clear()
            lastUrl = next
            invalidateTest()
        }
        ui.providerChips.setOnCheckedStateChangeListener { _, _ ->
            val next = PROVIDERS.firstOrNull { it.id == ui.providerChips.selectedTag } ?: return@setOnCheckedStateChangeListener
            if (next == preset) return@setOnCheckedStateChangeListener
            ui.apiKey.text?.clear()
            clearApiKeyRequested = false
            applyPresetDefaults(next, previous = preset)
            preset = next
            showFieldsFor(next)
            updateKeyActions()
            successfullyTested = null
            lastFailedTestProfile = null
            ui.testResult.visibility = View.GONE
        }
    }

    override fun onResume() {
        super.onResume()
        if (::ui.isInitialized) updatePasteKeyVisibility()
    }

    private fun installExplicitClearKeyAction() {
        val container = ui.apiKeyLayout.parent as? ViewGroup ?: return
        val clearButton = Button(this).apply {
            text = "Clear saved API key"
            isAllCaps = false
            visibility = if (existing?.apiKey?.isNotBlank() == true) View.VISIBLE else View.GONE
            setOnClickListener {
                MaterialAlertDialogBuilder(this@ModelEditActivity)
                    .setTitle("Clear saved API key?")
                    .setMessage("The saved credential will be removed when you save this model.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear key") { _, _ ->
                        clearApiKeyRequested = true
                        ui.apiKey.text?.clear()
                        visibility = View.GONE
                    }
                    .show()
            }
        }
        container.addView(clearButton, container.indexOfChild(ui.apiKeyLayout) + 1,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun updateKeyActions() {
        ui.freeKeyButton.visibility = if (freeKeyUrlForProvider(preset.id) != null) View.VISIBLE else View.GONE
        updatePasteKeyVisibility()
    }

    private fun updatePasteKeyVisibility() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val value = runCatching { clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty() }.getOrDefault("")
        ui.pasteKeyButton.visibility = if (isRecognizedFreeKey(preset.id, value)) View.VISIBLE else View.GONE
    }

    private fun pasteRecognizedKey() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val value = runCatching { clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty().trim() }.getOrDefault("")
        if (isRecognizedFreeKey(preset.id, value)) {
            val clean = sanitizeApiKey(value)
            ui.apiKey.setText(clean)
            clearApiKeyRequested = false
            ui.apiKey.setSelection(clean.length)
            ui.pasteKeyButton.visibility = View.GONE
        }
    }

    /** Fill in the new provider's defaults, but keep anything the user typed themselves. */
    private fun applyPresetDefaults(next: ProviderPreset, previous: ProviderPreset?) {
        fun untouched(current: String, oldDefault: String?) = current.isBlank() || current == oldDefault
        if (untouched(ui.name.text.toString(), previous?.label?.substringBefore(" ("))) ui.name.setText(next.label.substringBefore(" ("))
        if (untouched(ui.model.text.toString(), previous?.defaultModel)) ui.model.setText(next.defaultModel)
        ui.baseUrl.setText(next.defaultBaseUrl)
    }

    private fun showFieldsFor(p: ProviderPreset) {
        val local = p.id in setOf("lmstudio", "ollama", "custom")
        // Cloud providers have a fixed address, so only local/custom servers show it.
        ui.baseUrlLayout.visibility = if (local) View.VISIBLE else View.GONE
        ui.apiKeyLayout.visibility = if (p.needsKey || p.id == "custom") View.VISIBLE else View.GONE
        ui.apiKeyLayout.hint = getString(if (p.needsKey) R.string.api_key else R.string.api_key_optional)
        ui.effortSection.visibility = if (p.kind == ApiKind.ANTHROPIC) View.VISIBLE else View.GONE
        ui.providerHint.text = HINTS[p.id]?.let(::getString).orEmpty()
    }

    private fun current(): ModelProfile? {
        ui.apiKeyLayout.error = null
        ui.name.error = null
        val url = if (preset.needsKey) preset.defaultBaseUrl else ui.baseUrl.text.toString().trim().ifBlank { preset.defaultBaseUrl }
        if (!Endpoints.secure(url) && !Endpoints.isLoopback(url)) {
            ui.baseUrlLayout.error = "Use HTTPS for remote servers. HTTP is allowed only for localhost or 127.0.0.1."
            return null
        }
        ui.baseUrlLayout.error = null
        val enteredKey = if (preset.needsKey || preset.id == "custom") sanitizeApiKey(ui.apiKey.text.toString()) else ""
        val key = editedApiKey(existing, preset.id, url, enteredKey, clearApiKeyRequested)
        // Gemini picks its own model when the field is left empty or says "auto".
        val model = ui.model.text.toString().trim().ifBlank { preset.defaultModel.ifBlank { if (preset.id == "gemini") GeminiModels.AUTO else "" } }
        if (!clearApiKeyRequested && (preset.needsKey || (preset.id == "custom" && customRemoteRequiresApiKey(url))) && key.isBlank()) {
            ui.apiKeyLayout.error = "Remote Custom servers require an API key."
            return null
        }
        if (model.isBlank()) { ui.model.error = getString(R.string.enter_model_id); return null }
        return ModelProfile(
            id = existing?.id ?: java.util.UUID.randomUUID().toString(),
            name = ui.name.text.toString().trim().ifBlank { preset.label.substringBefore(" (") },
            providerId = preset.id,
            baseUrl = url,
            apiKey = key,
            model = model,
            effort = ui.effortChips.selectedTag ?: "medium",
        )
    }

    private fun test() {
        val profile = current() ?: return
        if (settings.aiMode == AiMode.OFFLINE && !Endpoints.isLocal(profile.baseUrl)) {
            ui.testResult.visibility = View.VISIBLE
            ui.testResult.setTextColor(color(R.color.danger))
            ui.testResult.setText(R.string.mode_offline_hint)
            return
        }
        ui.testButton.isEnabled = false
        ui.testButton.setText(R.string.testing)
        ui.testResult.visibility = View.GONE
        Thread {
            val result = runCatching { Llm.test(profile.toConfig()) }
            runOnUiThread {
                ui.testButton.isEnabled = true
                ui.testButton.setText(R.string.test_connection)
                ui.testResult.visibility = View.VISIBLE
                result.onSuccess {
                    ui.testResult.setTextColor(color(R.color.ok))
                    ui.testResult.text = getString(R.string.test_ok, profile.name, it.take(60)) + "\nBasic model response verified; tool-calling support is not tested here."
                    successfullyTested = profile
                    lastFailedTestProfile = null
                }.onFailure {
                    successfullyTested = null
                    lastFailedTestProfile = profile
                    ui.testResult.setTextColor(color(R.color.danger))
                    ui.testResult.text = "✗ ${ProviderHttpErrorHints.describe(it.message, profile.preset.label, profile.model)}"
                }
            }
        }.start()
    }

    private fun save() {
        val profile = current() ?: return
        if (lastFailedTestProfile == profile) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Connection test failed")
                .setMessage("The last test for this exact model configuration failed. Saving it as Primary may prevent AI replies. Save anyway?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save anyway") { _, _ -> persistProfile(profile) }
                .show()
            return
        }
        persistProfile(profile)
    }

    private fun persistProfile(profile: ModelProfile) {
        settings.saveProfile(profile, clearApiKey = clearApiKeyRequested)
        if (ui.primarySwitch.isChecked) settings.primaryId = profile.id
        successfullyTested = null
        lastFailedTestProfile = null
        finish()
    }

    private fun finishAfterTestCheck() {
        val tested = successfullyTested
        if (tested == null || tested == existing) { finish(); return }
        MaterialAlertDialogBuilder(this)
            .setTitle("Connection test passed")
            .setMessage("This tested model has not been saved. Save it before leaving?")
            .setNegativeButton("Leave without saving") { _, _ -> successfullyTested = null; finish() }
            .setPositiveButton("Save model") { _, _ -> save() }
            .show()
    }


    private fun confirmDelete() {
        val profile = existing ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.delete_model_title, profile.name))
            .setMessage(R.string.delete_model_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                settings.deleteProfile(profile.id)
                finish()
            }
            .show()
    }

    companion object {
        const val EXTRA_ID = "id"
        private val EFFORTS = mapOf(
            "low" to R.string.effort_low, "medium" to R.string.effort_medium, "high" to R.string.effort_high,
            "xhigh" to R.string.effort_xhigh, "max" to R.string.effort_max,
        )
        private val HINTS = mapOf(
            "anthropic" to R.string.help_anthropic,
            "openai" to R.string.help_openai,
            "lmstudio" to R.string.help_lmstudio,
            "ollama" to R.string.help_ollama,
            "openrouter" to R.string.help_openrouter,
            "gemini" to R.string.help_gemini,
            "groq" to R.string.help_groq,
            "nvidia" to R.string.help_nvidia_nim,
            "custom" to R.string.help_custom,
        )
    }
}
