package com.jarvis.assistant.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.jarvis.assistant.security.AppIntegrityGuard
import com.jarvis.assistant.service.JarvisService
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import com.jarvis.assistant.R
import com.jarvis.assistant.Settings
import com.jarvis.assistant.databinding.ActivityMainBinding

/** Home / Models / Settings, switched with the bottom bar. */
class MainActivity : AppCompatActivity() {

    private lateinit var ui: ActivityMainBinding
    private var bootPermissionRequestPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val integrity = AppIntegrityGuard.verify(this)
        if (!integrity.valid) {
            Toast.makeText(this, "Jarvis security verification failed. Reinstall from a trusted build.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val settings = Settings(this)
        if (!settings.onboarded) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ui.root.padForSystemBars()
        // The root already keeps clear of the navigation bar, so the bottom bar mustn't add its own padding.
        ViewCompat.setOnApplyWindowInsetsListener(ui.nav) { _, insets -> insets }
        ui.nav.setOnItemSelectedListener { item ->
            show(
                when (item.itemId) {
                    R.id.nav_models -> ModelsFragment()
                    R.id.nav_settings -> SettingsFragment()
                    else -> HomeFragment()
                }
            )
            true
        }
        if (savedInstanceState == null) {
            ui.nav.selectedItemId = intent.getIntExtra(EXTRA_TAB, R.id.nav_home)
            // Ask for anything Android lets an app request directly, every time it's missing.
            if (!intent.getBooleanExtra(EXTRA_START_AFTER_BOOT, false) && !Setup.isDone(this, Setup.Item.MICROPHONE)) {
                requestPermissions(Setup.PERMISSIONS, 1)
            }
        }
        if (intent.getBooleanExtra(EXTRA_START_AFTER_BOOT, false)) startAfterBootWhenAllowed()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_AFTER_BOOT, false)) startAfterBootWhenAllowed()
    }

    private fun startAfterBootWhenAllowed() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            intent.removeExtra(EXTRA_START_AFTER_BOOT)
            if (!JarvisService.start(this)) Toast.makeText(this, R.string.boot_start_failed, Toast.LENGTH_LONG).show()
            return
        }
        if (!bootPermissionRequestPending) {
            bootPermissionRequestPending = true
            requestPermissions(Setup.PERMISSIONS, BOOT_PERMISSION_REQUEST)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            (supportFragmentManager.findFragmentById(R.id.pages) as? SettingsFragment)?.refreshSetupRows()
            return
        }
        if (requestCode != BOOT_PERMISSION_REQUEST) return
        bootPermissionRequestPending = false
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            intent.removeExtra(EXTRA_START_AFTER_BOOT)
            if (!JarvisService.start(this)) Toast.makeText(this, R.string.boot_start_failed, Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, R.string.needs_mic, Toast.LENGTH_LONG).show()
        }
    }

    fun goTo(tabId: Int) { ui.nav.selectedItemId = tabId }

    private fun show(fragment: Fragment) {
        supportFragmentManager.beginTransaction().replace(R.id.pages, fragment).commit()
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val EXTRA_START_AFTER_BOOT = "start_after_boot"
        private const val BOOT_PERMISSION_REQUEST = 702
        private const val NOTIFICATION_PERMISSION_REQUEST = 703
    }
}
